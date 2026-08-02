package one.vpl.taskservice.db;

import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface SessionDao {

    @SqlUpdate("""
            INSERT INTO user_sessions (token, user_id, created_at)
            VALUES (:token, :userId, :createdAt)
            """)
    void insert(@Bind("token") String token,
                @Bind("userId") UUID userId,
                @Bind("createdAt") Instant createdAt);

    @SqlQuery("SELECT user_id FROM user_sessions WHERE token = :token")
    Optional<UUID> findUserIdByToken(@Bind("token") String token);

    @SqlUpdate("DELETE FROM user_sessions WHERE token = :token")
    int delete(@Bind("token") String token);
}
