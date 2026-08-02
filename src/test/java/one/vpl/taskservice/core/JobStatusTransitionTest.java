package one.vpl.taskservice.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobStatusTransitionTest {

    @Test
    void allowsPendingToRunning() {
        assertTrue(JobStatusTransition.isAllowed(JobStatus.PENDING, JobStatus.RUNNING));
    }

    @Test
    void allowsRunningToTerminalStates() {
        assertTrue(JobStatusTransition.isAllowed(JobStatus.RUNNING, JobStatus.COMPLETED));
        assertTrue(JobStatusTransition.isAllowed(JobStatus.RUNNING, JobStatus.FAILED));
    }

    @Test
    void rejectsPendingToCompleted() {
        assertFalse(JobStatusTransition.isAllowed(JobStatus.PENDING, JobStatus.COMPLETED));
    }

    @Test
    void rejectsTransitionsOutOfTerminalStates() {
        assertTrue(JobStatusTransition.allowedTargets(JobStatus.COMPLETED).isEmpty());
        assertTrue(JobStatusTransition.allowedTargets(JobStatus.FAILED).isEmpty());
        assertFalse(JobStatusTransition.isAllowed(JobStatus.COMPLETED, JobStatus.RUNNING));
        assertFalse(JobStatusTransition.isAllowed(JobStatus.FAILED, JobStatus.RUNNING));
    }

    @Test
    void pendingToFailedIsOnlyAllowedAsAbort() {
        assertFalse(JobStatusTransition.isAllowed(JobStatus.PENDING, JobStatus.FAILED));
        assertTrue(JobStatusTransition.isAbortAllowed(JobStatus.PENDING));
        assertTrue(JobStatusTransition.isAbortAllowed(JobStatus.RUNNING));
        assertFalse(JobStatusTransition.isAbortAllowed(JobStatus.COMPLETED));
    }

    @Test
    void requireAllowedThrowsOnIllegalTransition() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> JobStatusTransition.requireAllowed(JobStatus.COMPLETED, JobStatus.RUNNING));
        assertEquals("Illegal job status transition: COMPLETED -> RUNNING", error.getMessage());
    }

    @Test
    void terminalFlagMatchesTransitionTable() {
        assertTrue(JobStatus.COMPLETED.isTerminal());
        assertTrue(JobStatus.FAILED.isTerminal());
        assertFalse(JobStatus.PENDING.isTerminal());
        assertFalse(JobStatus.RUNNING.isTerminal());
    }
}
