package one.vpl.taskservice.db;

import one.vpl.taskservice.core.User;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserDao {

    @SqlUpdate("""
            INSERT INTO users (id, login, password_hash, created_at)
            VALUES (:id, :login, :passwordHash, :createdAt)
            """)
    void insert(@Bind("id") UUID id,
                @Bind("login") String login,
                @Bind("passwordHash") String passwordHash,
                @Bind("createdAt") Instant createdAt);

    @SqlQuery("""
            SELECT id, login, password_hash, created_at
            FROM users
            WHERE login = :login
            """)
    Optional<User> findByLogin(@Bind("login") String login);

    @SqlQuery("""
            SELECT id, login, password_hash, created_at
            FROM users
            WHERE id = :id
            """)
    Optional<User> findById(@Bind("id") UUID id);
}
