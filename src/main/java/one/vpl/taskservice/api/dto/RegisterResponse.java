package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record RegisterResponse(
        @JsonProperty("userId") String userId,
        @JsonProperty("login") String login) {
}
