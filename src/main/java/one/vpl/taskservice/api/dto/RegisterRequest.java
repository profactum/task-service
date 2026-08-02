package one.vpl.taskservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * toString() переопределён так, чтобы пароль не попал в логи или в текст
 * исключения при ошибке десериализации/валидации.
 */
public record RegisterRequest(
        @JsonProperty("login") String login,
        @JsonProperty("password") String password) {

    @Override
    public String toString() {
        return "RegisterRequest{login=" + login + '}';
    }
}
