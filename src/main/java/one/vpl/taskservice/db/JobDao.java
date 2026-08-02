package one.vpl.taskservice.db;

import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.core.JobStatus;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Все методы, выполняемые в пользовательском контексте, фильтруют по user_id
 * прямо в SQL: владелец не проверяется в Java после загрузки строки.
 *
 * Все переходы статуса выполняются условным UPDATE с проверкой ожидаемого
 * текущего статуса, поэтому гонка двух конкурирующих переходов разрешается
 * PostgreSQL, а не Java-кодом: проигравший получит 0 обновленных строк.
 */
public interface JobDao {

    @SqlUpdate("""
            INSERT INTO jobs (id, user_id, status, progress, error_message, created_at, updated_at)
            VALUES (:id, :userId, :status, :progress, :errorMessage, :createdAt, :updatedAt)
            """)
    void insert(@Bind("id") UUID id,
                @Bind("userId") UUID userId,
                @Bind("status") JobStatus status,
                @Bind("progress") int progress,
                @Bind("errorMessage") String errorMessage,
                @Bind("createdAt") Instant createdAt,
                @Bind("updatedAt") Instant updatedAt);

    @SqlQuery("""
            SELECT id, user_id, status, progress, error_message, created_at, updated_at
            FROM jobs
            WHERE id = :id AND user_id = :userId
            """)
    Optional<Job> findByIdAndUser(@Bind("id") UUID id, @Bind("userId") UUID userId);

    @SqlQuery("""
            SELECT id, user_id, status, progress, error_message, created_at, updated_at
            FROM jobs
            WHERE user_id = :userId
            ORDER BY created_at DESC
            """)
    List<Job> listByUser(@Bind("userId") UUID userId);

    @SqlUpdate("""
            UPDATE jobs
            SET status = :newStatus, updated_at = :updatedAt
            WHERE id = :id AND user_id = :userId AND status = :expectedStatus
            """)
    int updateStatus(@Bind("id") UUID id,
                     @Bind("userId") UUID userId,
                     @Bind("expectedStatus") JobStatus expectedStatus,
                     @Bind("newStatus") JobStatus newStatus,
                     @Bind("updatedAt") Instant updatedAt);

    @SqlUpdate("""
            UPDATE jobs
            SET progress = :progress, updated_at = :updatedAt
            WHERE id = :id AND user_id = :userId AND status = :expectedStatus
            """)
    int updateProgress(@Bind("id") UUID id,
                       @Bind("userId") UUID userId,
                       @Bind("expectedStatus") JobStatus expectedStatus,
                       @Bind("progress") int progress,
                       @Bind("updatedAt") Instant updatedAt);

    @SqlUpdate("""
            UPDATE jobs
            SET status = 'COMPLETED', progress = 100, error_message = NULL, updated_at = :updatedAt
            WHERE id = :id AND user_id = :userId AND status = :expectedStatus
            """)
    int markCompleted(@Bind("id") UUID id,
                      @Bind("userId") UUID userId,
                      @Bind("expectedStatus") JobStatus expectedStatus,
                      @Bind("updatedAt") Instant updatedAt);

    @SqlUpdate("""
            UPDATE jobs
            SET status = 'FAILED', error_message = :errorMessage, updated_at = :updatedAt
            WHERE id = :id AND user_id = :userId AND status = :expectedStatus
            """)
    int markFailed(@Bind("id") UUID id,
                   @Bind("userId") UUID userId,
                   @Bind("expectedStatus") JobStatus expectedStatus,
                   @Bind("errorMessage") String errorMessage,
                   @Bind("updatedAt") Instant updatedAt);

    /**
     * Восстановление состояния при старте: незавершенные задания предыдущего
     * запуска переводятся в терминальный статус. Автоматическое возобновление
     * выполнения не производится.
     */
    @SqlUpdate("""
            UPDATE jobs
            SET status = 'FAILED', error_message = :errorMessage, updated_at = :updatedAt
            WHERE status IN ('PENDING', 'RUNNING')
            """)
    int failUnfinishedJobs(@Bind("errorMessage") String errorMessage,
                           @Bind("updatedAt") Instant updatedAt);
}
