package one.vpl.taskservice.auth;

import at.favre.lib.crypto.bcrypt.BCrypt;

import java.nio.charset.StandardCharsets;

/**
 * BCrypt: намеренно медленное хэширование. SHA-256 и другие быстрые функции
 * для паролей не применяются.
 */
public class PasswordHasher {

    public static final int DEFAULT_COST = 12;

    private final int cost;

    public PasswordHasher(int cost) {
        if (cost < 4 || cost > 31) {
            throw new IllegalArgumentException("BCrypt cost must be within [4, 31]");
        }
        this.cost = cost;
    }

    public PasswordHasher() {
        this(DEFAULT_COST);
    }

    public String hash(String rawPassword) {
        return BCrypt.withDefaults().hashToString(cost, rawPassword.toCharArray());
    }

    public boolean verify(String rawPassword, String passwordHash) {
        BCrypt.Result result = BCrypt.verifyer()
                .verify(rawPassword.getBytes(StandardCharsets.UTF_8),
                        passwordHash.getBytes(StandardCharsets.UTF_8));
        return result.verified;
    }
}
