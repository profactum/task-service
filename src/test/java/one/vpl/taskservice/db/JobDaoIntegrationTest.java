package one.vpl.taskservice.db;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.core.JobStatus;
import one.vpl.taskservice.db.mapper.JobRowMapper;
import one.vpl.taskservice.db.mapper.UserRowMapper;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.sqlobject.SqlObjectPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Интеграционный тест DAO. Локально установленный PostgreSQL не требуется:
 * база поднимается в контейнере, миграции применяются тем же changelog,
 * что и в приложении.
 */
@Testcontainers
class JobDaoIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("taskservice")
            .withUsername("taskservice")
            .withPassword("taskservice");

    private static Jdbi jdbi;

    private UserDao userDao;
    private JobDao jobDao;

    private UUID owner;
    private UUID stranger;

    @BeforeAll
    static void applyMigrations() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));
            try (Liquibase liquibase = new Liquibase(
                    "db/migration/migrations.xml", new ClassLoaderResourceAccessor(), database)) {
                liquibase.update(new Contexts(), new LabelExpression());
            }
        }

        jdbi = Jdbi.create(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbi.installPlugin(new SqlObjectPlugin());
        jdbi.registerRowMapper(new UserRowMapper());
        jdbi.registerRowMapper(new JobRowMapper());
    }

    @BeforeEach
    void setUp() {
        userDao = jdbi.onDemand(UserDao.class);
        jobDao = jdbi.onDemand(JobDao.class);

        jdbi.useHandle(handle -> {
            handle.execute("DELETE FROM jobs");
            handle.execute("DELETE FROM user_sessions");
            handle.execute("DELETE FROM users");
        });

        owner = createUser("owner");
        stranger = createUser("stranger");
    }

    @Test
    void userSeesOnlyOwnJobs() {
        UUID ownerJob = createJob(owner);
        UUID strangerJob = createJob(stranger);

        List<Job> ownerJobs = jobDao.listByUser(owner);

        assertEquals(1, ownerJobs.size());
        assertEquals(ownerJob, ownerJobs.getFirst().id());
        assertEquals(JobStatus.PENDING, ownerJobs.getFirst().status());

        List<Job> strangerJobs = jobDao.listByUser(stranger);
        assertEquals(1, strangerJobs.size());
        assertEquals(strangerJob, strangerJobs.getFirst().id());
    }

    @Test
    void foreignJobIsNotFound() {
        UUID strangerJob = createJob(stranger);

        Optional<Job> asOwner = jobDao.findByIdAndUser(strangerJob, owner);
        assertTrue(asOwner.isEmpty());

        Optional<Job> asStranger = jobDao.findByIdAndUser(strangerJob, stranger);
        assertTrue(asStranger.isPresent());
    }

    @Test
    void foreignJobCannotBeUpdated() {
        UUID strangerJob = createJob(stranger);
        Instant now = Instant.now();

        assertEquals(0, jobDao.updateStatus(strangerJob, owner, JobStatus.PENDING, JobStatus.RUNNING, now));
        assertEquals(0, jobDao.updateProgress(strangerJob, owner, JobStatus.PENDING, 50, now));
        assertEquals(0, jobDao.markCompleted(strangerJob, owner, JobStatus.PENDING, now));
        assertEquals(0, jobDao.markFailed(strangerJob, owner, JobStatus.PENDING, "hacked", now));

        Job untouched = jobDao.findByIdAndUser(strangerJob, stranger).orElseThrow();
        assertEquals(JobStatus.PENDING, untouched.status());
        assertEquals(0, untouched.progress());
    }

    @Test
    void statusUpdateIsConditionalOnExpectedStatus() {
        UUID jobId = createJob(owner);
        Instant now = Instant.now();

        assertEquals(1, jobDao.updateStatus(jobId, owner, JobStatus.PENDING, JobStatus.RUNNING, now));
        // Повторный переход из PENDING невозможен: статус уже RUNNING.
        assertEquals(0, jobDao.updateStatus(jobId, owner, JobStatus.PENDING, JobStatus.RUNNING, now));

        assertEquals(1, jobDao.markCompleted(jobId, owner, JobStatus.RUNNING, now));
        Job completed = jobDao.findByIdAndUser(jobId, owner).orElseThrow();
        assertEquals(JobStatus.COMPLETED, completed.status());
        assertEquals(100, completed.progress());
    }

    @Test
    void unfinishedJobsAreFailedOnStartup() {
        UUID pending = createJob(owner);
        UUID running = createJob(stranger);
        Instant now = Instant.now();
        jobDao.updateStatus(running, stranger, JobStatus.PENDING, JobStatus.RUNNING, now);

        int affected = jobDao.failUnfinishedJobs("Service restarted before job completion", now);

        assertEquals(2, affected);
        assertEquals(JobStatus.FAILED, jobDao.findByIdAndUser(pending, owner).orElseThrow().status());
        Job recoveredRunning = jobDao.findByIdAndUser(running, stranger).orElseThrow();
        assertEquals(JobStatus.FAILED, recoveredRunning.status());
        assertEquals("Service restarted before job completion", recoveredRunning.errorMessage());
    }

    private UUID createUser(String login) {
        UUID id = UUID.randomUUID();
        userDao.insert(id, login, "not-a-real-hash", Instant.now());
        return id;
    }

    private UUID createJob(UUID userId) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jobDao.insert(id, userId, JobStatus.PENDING, 0, null, now, now);
        return id;
    }
}
