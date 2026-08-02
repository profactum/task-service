package one.vpl.taskservice.auth;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Криптографически случайный opaque token. JWT не используется:
 * состояние сессии хранится в PostgreSQL.
 */
public final class SessionToken {

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private SessionToken() {
    }

    public static String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return ENCODER.encodeToString(bytes);
    }
}
