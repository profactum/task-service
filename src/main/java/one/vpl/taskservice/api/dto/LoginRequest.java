package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record LoginRequest(
        @JsonProperty("login") String login,
        @JsonProperty("password") String password) {

    @Override
    public String toString() {
        return "LoginRequest{login=" + login + '}';
    }
}
