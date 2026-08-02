package one.vpl.taskservice.services;

import one.vpl.taskservice.api.exception.ApiException;
import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.core.JobStatus;
import one.vpl.taskservice.db.JobDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JobServiceTest {

    private JobDao jobDao;
    private JobExecutionService executionService;
    private JobService jobService;

    @BeforeEach
    void setUp() {
        jobDao = mock(JobDao.class);
        executionService = mock(JobExecutionService.class);
        jobService = new JobService(jobDao, executionService);
    }

    @Test
    void returns404WhenDaoDoesNotFindJobForUser() {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        when(jobDao.findByIdAndUser(jobId, userId)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> jobService.getJob(userId, jobId));

        assertEquals(404, error.getStatus());
        assertEquals("JOB_NOT_FOUND", error.getCode());
    }

    @Test
    void returnsJobWhenDaoFindsItForUser() {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        Instant now = Instant.now();
        Job job = new Job(jobId, userId, JobStatus.RUNNING, 40, null, now, now);
        when(jobDao.findByIdAndUser(jobId, userId)).thenReturn(Optional.of(job));

        assertEquals(job, jobService.getJob(userId, jobId));
    }

    @Test
    void createsPendingJobAndSubmitsItToExecutor() {
        UUID userId = UUID.randomUUID();

        Job created = jobService.createJob(userId);

        assertEquals(JobStatus.PENDING, created.status());
        assertEquals(0, created.progress());
        assertEquals(userId, created.userId());
        verify(jobDao).insert(eq(created.id()), eq(userId), eq(JobStatus.PENDING), anyInt(),
                isNull(), any(Instant.class), any(Instant.class));
        verify(executionService).submit(created);
    }

    @Test
    void listsOnlyJobsReturnedByDaoForThatUser() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Job job = new Job(UUID.randomUUID(), userId, JobStatus.COMPLETED, 100, null, now, now);
        when(jobDao.listByUser(userId)).thenReturn(List.of(job));

        assertEquals(List.of(job), jobService.listJobs(userId));
    }
}
