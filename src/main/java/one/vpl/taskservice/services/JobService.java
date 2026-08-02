package one.vpl.taskservice.services;

import one.vpl.taskservice.api.exception.NotFoundException;
import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.core.JobStatus;
import one.vpl.taskservice.db.JobDao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class JobService {

    private static final Logger LOG = LoggerFactory.getLogger(JobService.class);

    private final JobDao jobDao;
    private final JobExecutionService executionService;

    public JobService(JobDao jobDao, JobExecutionService executionService) {
        this.jobDao = jobDao;
        this.executionService = executionService;
    }

    /**
     * Запись создается до передачи в пул: PostgreSQL остается источником истины
     * даже если задание будет немедленно отклонено.
     */
    public Job createJob(UUID userId) {
        Instant now = Instant.now();
        Job job = new Job(UUID.randomUUID(), userId, JobStatus.PENDING, 0, null, now, now);
        jobDao.insert(job.id(), job.userId(), job.status(), job.progress(), job.errorMessage(),
                job.createdAt(), job.updatedAt());
        LOG.info("Created job {} for user {}", job.id(), userId);

        executionService.submit(job);
        return job;
    }

    public List<Job> listJobs(UUID userId) {
        return jobDao.listByUser(userId);
    }

    /**
     * Чужое задание неотличимо от несуществующего: владелец проверяется
     * в SQL, наружу в обоих случаях уходит 404.
     */
    public Job getJob(UUID userId, UUID jobId) {
        return jobDao.findByIdAndUser(jobId, userId)
                .orElseThrow(NotFoundException::job);
    }

    /**
     * Восстановление состояния при старте сервиса. Выполнение не возобновляется.
     */
    public int failUnfinishedJobsOnStartup() {
        int affected = jobDao.failUnfinishedJobs(JobExecutionService.RESTART_MESSAGE, Instant.now());
        if (affected > 0) {
            LOG.warn("Marked {} unfinished job(s) as FAILED after service restart", affected);
        }
        return affected;
    }
}
