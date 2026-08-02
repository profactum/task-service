package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import one.vpl.taskservice.core.Job;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobResponse(
        @JsonProperty("jobId") String jobId,
        @JsonProperty("status") String status,
        @JsonProperty("progress") int progress,
        @JsonProperty("errorMessage") String errorMessage,
        @JsonProperty("createdAt") Instant createdAt,
        @JsonProperty("updatedAt") Instant updatedAt) {

    public static JobResponse from(Job job) {
        return new JobResponse(
                job.id().toString(),
                job.status().name(),
                job.progress(),
                job.errorMessage(),
                job.createdAt(),
                job.updatedAt());
    }
}
