package one.vpl.taskservice.core;

import java.time.Instant;
import java.util.UUID;

/**
 * passwordHash намеренно исключён из toString(), чтобы хэш пароля не попал
 * в логи при логировании объекта целиком.
 */
public record User(UUID id, String login, String passwordHash, Instant createdAt) {

    @Override
    public String toString() {
        return "User{id=" + id + ", login=" + login + ", createdAt=" + createdAt + '}';
    }
}
