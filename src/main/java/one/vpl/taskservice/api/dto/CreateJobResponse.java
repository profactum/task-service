package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CreateJobResponse(
        @JsonProperty("jobId") String jobId,
        @JsonProperty("status") String status) {
}
