package one.vpl.taskservice.auth;

import one.vpl.taskservice.api.exception.UnauthorizedException;
import one.vpl.taskservice.db.SessionDao;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Проверка opaque-токена. Значение токена никогда не логируется и не
 * включается в сообщения об ошибках.
 */
public class TokenAuthenticator {

    private static final String BEARER_PREFIX = "bearer ";

    private final SessionDao sessionDao;

    public TokenAuthenticator(SessionDao sessionDao) {
        this.sessionDao = sessionDao;
    }

    /**
     * Аутентификация REST-запроса по заголовку Authorization.
     * Сам заголовок наружу и в логи не попадает.
     */
    public AuthenticatedUser requireUser(String authorizationHeader) {
        String token = extractBearerToken(authorizationHeader)
                .orElseThrow(UnauthorizedException::invalidToken);
        return authenticate(token)
                .map(AuthenticatedUser::new)
                .orElseThrow(UnauthorizedException::invalidToken);
    }

    /**
     * Аутентификация по «голому» токену. Используется при WebSocket upgrade,
     * где токен приходит query-параметром.
     */
    public Optional<UUID> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return sessionDao.findUserIdByToken(token);
    }

    private static Optional<String> extractBearerToken(String authorizationHeader) {
        if (authorizationHeader == null) {
            return Optional.empty();
        }
        String header = authorizationHeader.trim();
        if (header.length() <= BEARER_PREFIX.length()
                || !header.substring(0, BEARER_PREFIX.length()).toLowerCase(Locale.ROOT).equals(BEARER_PREFIX)) {
            return Optional.empty();
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }
}
