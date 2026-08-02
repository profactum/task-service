package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Значение токена возвращается клиенту, но не логируется: toString()
 * его не раскрывает.
 */
public record LoginResponse(
        @JsonProperty("token") String token,
        @JsonProperty("userId") String userId) {

    @Override
    public String toString() {
        return "LoginResponse{userId=" + userId + '}';
    }
}
