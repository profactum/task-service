package one.vpl.taskservice.services;

import io.dropwizard.lifecycle.Managed;
import one.vpl.taskservice.JobExecutorFactory;
import one.vpl.taskservice.api.exception.CapacityExceededException;
import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.core.JobStatus;
import one.vpl.taskservice.db.JobDao;
import one.vpl.taskservice.websocket.JobEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Управляемый пул исполнителей фоновых заданий.
 *
 * Пул строится явно: фиксированное число worker-потоков, ограниченная очередь
 * ArrayBlockingQueue и AbortPolicy. ForkJoinPool.commonPool() и
 * CompletableFuture.runAsync() без executor не используются: они не дают
 * контроля над размером очереди и над остановкой сервиса, а поток на запрос
 * не ограничивает нагрузку вообще.
 *
 * Жизненным циклом управляет Dropwizard через Managed, поэтому пул
 * останавливается вместе с сервером, а не через shutdown hook.
 */
public class JobExecutionService implements Managed {

    private static final Logger LOG = LoggerFactory.getLogger(JobExecutionService.class);

    static final String REJECTED_MESSAGE = "Executor capacity exceeded";
    static final String RESTART_MESSAGE = "Service restarted before job completion";
    private static final String INTERRUPTED_MESSAGE = "Service is shutting down before job completion";

    private static final int PROGRESS_STEPS = 20;
    private static final long STEP_MILLIS = 1_000L;
    private static final int PROGRESS_PER_STEP = 100 / PROGRESS_STEPS;

    private final JobDao jobDao;
    private final JobEventPublisher eventPublisher;
    private final ThreadPoolExecutor executor;
    private final long shutdownTimeoutSeconds;

    public JobExecutionService(JobDao jobDao, JobEventPublisher eventPublisher, JobExecutorFactory factory) {
        this.jobDao = jobDao;
        this.eventPublisher = eventPublisher;
        this.shutdownTimeoutSeconds = factory.getShutdownTimeoutSeconds();
        this.executor = new ThreadPoolExecutor(
                factory.getPoolSize(),
                factory.getPoolSize(),
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(factory.getQueueCapacity()),
                namedThreadFactory(),
                // AbortPolicy: переполнение пула должно быть видимой ошибкой,
                // а не молчаливым выполнением задачи в HTTP-потоке.
                new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * Передает уже созданное (PENDING) задание в пул.
     *
     * Если пул и очередь заполнены, задание условно переводится PENDING -> FAILED,
     * чтобы оно не осталось в PENDING навсегда, и вызывающему сообщается о
     * перегрузке. RejectedExecutionException наружу не пробрасывается.
     */
    public void submit(Job job) {
        try {
            executor.execute(() -> runJob(job));
        } catch (RejectedExecutionException e) {
            LOG.warn("Job {} rejected: executor pool and queue are saturated", job.id());
            failJob(job, JobStatus.PENDING, REJECTED_MESSAGE);
            throw new CapacityExceededException();
        }
    }

    /**
     * Имитация выполнения примерно 20 секунд. Каждый шаг прогресса
     * сохраняется в PostgreSQL и рассылается владельцу по WebSocket.
     */
    private void runJob(Job job) {
        Instant startedAt = Instant.now();
        // Условный переход PENDING -> RUNNING. Ноль обновленных строк означает,
        // что состояние уже изменил кто-то другой (например, восстановление при
        // старте), и выполнять задание нельзя.
        if (jobDao.updateStatus(job.id(), job.userId(), JobStatus.PENDING, JobStatus.RUNNING, startedAt) == 0) {
            LOG.warn("Job {} is no longer PENDING, execution skipped", job.id());
            return;
        }
        publish(job.withStatus(JobStatus.RUNNING, 0, null, startedAt));

        try {
            for (int step = 1; step <= PROGRESS_STEPS; step++) {
                TimeUnit.MILLISECONDS.sleep(STEP_MILLIS);
                int progress = step * PROGRESS_PER_STEP;
                Instant now = Instant.now();
                if (jobDao.updateProgress(job.id(), job.userId(), JobStatus.RUNNING, progress, now) == 0) {
                    LOG.warn("Job {} is no longer RUNNING, execution aborted", job.id());
                    return;
                }
                publish(job.withStatus(JobStatus.RUNNING, progress, null, now));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.info("Job {} interrupted during shutdown", job.id());
            failJob(job, JobStatus.RUNNING, INTERRUPTED_MESSAGE);
            return;
        } catch (RuntimeException e) {
            LOG.error("Job {} failed", job.id(), e);
            failJob(job, JobStatus.RUNNING, "Job execution failed");
            return;
        }

        Instant finishedAt = Instant.now();
        if (jobDao.markCompleted(job.id(), job.userId(), JobStatus.RUNNING, finishedAt) == 0) {
            LOG.warn("Job {} could not be completed: unexpected status change", job.id());
            return;
        }
        publish(job.withStatus(JobStatus.COMPLETED, 100, null, finishedAt));
    }

    private void failJob(Job job, JobStatus expectedStatus, String errorMessage) {
        Instant now = Instant.now();
        if (jobDao.markFailed(job.id(), job.userId(), expectedStatus, errorMessage, now) > 0) {
            publish(job.withStatus(JobStatus.FAILED, job.progress(), errorMessage, now));
        }
    }

    private void publish(Job job) {
        eventPublisher.publish(job);
    }

    @Override
    public void start() {
        LOG.info("Job executor started with pool size {} and queue capacity {}",
                executor.getCorePoolSize(), executor.getQueue().remainingCapacity());
    }

    /**
     * Останов в два этапа: сначала прекращается прием новых задач, затем
     * ограниченное ожидание, затем принудительное прерывание оставшихся.
     */
    @Override
    public void stop() throws InterruptedException {
        LOG.info("Shutting down job executor, waiting up to {}s", shutdownTimeoutSeconds);
        executor.shutdown();
        if (!executor.awaitTermination(shutdownTimeoutSeconds, TimeUnit.SECONDS)) {
            LOG.warn("Job executor did not terminate in time, interrupting running jobs");
            executor.shutdownNow();
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                LOG.warn("Job executor still has running threads after forced shutdown");
            }
        }
    }

    private static ThreadFactory namedThreadFactory() {
        AtomicInteger counter = new AtomicInteger(1);
        return runnable -> {
            Thread thread = new Thread(runnable, "job-worker-" + counter.getAndIncrement());
            thread.setDaemon(false);
            return thread;
        };
    }
}
