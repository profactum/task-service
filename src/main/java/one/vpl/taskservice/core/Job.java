package one.vpl.taskservice.core;

import java.time.Instant;
import java.util.UUID;

public record Job(
        UUID id,
        UUID userId,
        JobStatus status,
        int progress,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt) {

    public Job withStatus(JobStatus newStatus, int newProgress, String newErrorMessage, Instant now) {
        return new Job(id, userId, newStatus, newProgress, newErrorMessage, createdAt, now);
    }
}
