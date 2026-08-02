package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import one.vpl.taskservice.core.Job;

import java.time.Instant;

/**
 * Событие, отправляемое в WebSocket владельцу задания.
 * errorMessage присутствует только у заданий, завершившихся ошибкой.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobProgressEvent(
        @JsonProperty("jobId") String jobId,
        @JsonProperty("status") String status,
        @JsonProperty("progress") int progress,
        @JsonProperty("updatedAt") Instant updatedAt,
        @JsonProperty("errorMessage") String errorMessage) {

    public static JobProgressEvent from(Job job) {
        return new JobProgressEvent(
                job.id().toString(),
                job.status().name(),
                job.progress(),
                job.updatedAt(),
                job.errorMessage());
    }
}
