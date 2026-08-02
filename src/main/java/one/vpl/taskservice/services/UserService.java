package one.vpl.taskservice.services;

import one.vpl.taskservice.api.exception.ConflictException;
import one.vpl.taskservice.api.exception.UnauthorizedException;
import one.vpl.taskservice.api.exception.ValidationException;
import one.vpl.taskservice.auth.PasswordHasher;
import one.vpl.taskservice.auth.SessionToken;
import one.vpl.taskservice.core.User;
import one.vpl.taskservice.db.SessionDao;
import one.vpl.taskservice.db.UserDao;
import org.jdbi.v3.core.statement.UnableToExecuteStatementException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public class UserService {

    private static final Logger LOG = LoggerFactory.getLogger(UserService.class);

    private static final String UNIQUE_VIOLATION = "23505";
    private static final int MIN_LOGIN_LENGTH = 3;
    private static final int MAX_LOGIN_LENGTH = 64;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final UserDao userDao;
    private final SessionDao sessionDao;
    private final PasswordHasher passwordHasher;

    public UserService(UserDao userDao, SessionDao sessionDao, PasswordHasher passwordHasher) {
        this.userDao = userDao;
        this.sessionDao = sessionDao;
        this.passwordHasher = passwordHasher;
    }

    public User register(String login, String password) {
        validateLogin(login);
        validatePassword(password);

        UUID id = UUID.randomUUID();
        String passwordHash = passwordHasher.hash(password);

        try {
            userDao.insert(id, login, passwordHash, Instant.now());
        } catch (UnableToExecuteStatementException e) {
            if (isUniqueViolation(e)) {
                throw ConflictException.loginAlreadyExists();
            }
            throw e;
        }

        LOG.info("Registered user {}", id);
        return new User(id, login, passwordHash, Instant.now());
    }

    /**
     * Возвращает новый opaque token. Значение токена не логируется.
     */
    public LoginResult login(String login, String password) {
        validateLogin(login);
        validatePassword(password);

        Optional<User> user = userDao.findByLogin(login);
        if (user.isEmpty() || !passwordHasher.verify(password, user.get().passwordHash())) {
            throw UnauthorizedException.invalidCredentials();
        }

        String token = SessionToken.generate();
        sessionDao.insert(token, user.get().id(), Instant.now());
        LOG.info("Issued session token for user {}", user.get().id());
        return new LoginResult(token, user.get().id());
    }

    private static void validateLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new ValidationException("Field 'login' is required");
        }
        if (login.length() < MIN_LOGIN_LENGTH || login.length() > MAX_LOGIN_LENGTH) {
            throw new ValidationException(
                    "Field 'login' must be between " + MIN_LOGIN_LENGTH + " and " + MAX_LOGIN_LENGTH + " characters");
        }
    }

    private static void validatePassword(String password) {
        if (password == null || password.isEmpty()) {
            throw new ValidationException("Field 'password' is required");
        }
        if (password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw new ValidationException(
                    "Field 'password' must be between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH + " characters");
        }
    }

    private static boolean isUniqueViolation(UnableToExecuteStatementException e) {
        Throwable cause = e.getCause();
        return cause instanceof SQLException sqlException && UNIQUE_VIOLATION.equals(sqlException.getSQLState());
    }

    public record LoginResult(String token, UUID userId) {

        @Override
        public String toString() {
            return "LoginResult{userId=" + userId + '}';
        }
    }
}
