package com.cie.attainment.auth.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT settings.
 *
 * <p>HS256 requires a key of at least 256 bits. The secret has no default: a missing or short
 * secret fails application startup rather than silently signing tokens with a weak key. Tokens are
 * stateless; logout is handled by revoking the token's {@code jti}.</p>
 *
 * @param secret  shared secret, at least 32 UTF-8 bytes
 * @param ttl     access-token lifetime; the phase-1 decision is 60 minutes
 * @param issuer  {@code iss} claim, also validated on decode
 */
@ConfigurationProperties(prefix = "app.auth.jwt")
public record JwtProperties(String secret, Duration ttl, String issuer) {

    private static final int MINIMUM_SECRET_BYTES = 32;

    public JwtProperties {
        ttl = ttl == null ? Duration.ofMinutes(60) : ttl;
        issuer = issuer == null || issuer.isBlank() ? "cie-attainment" : issuer.trim();

        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException(
                    "APP_JWT_SECRET is required: set a random secret of at least 32 characters");
        }
        String trimmedSecret = secret.trim();
        if (trimmedSecret.getBytes(StandardCharsets.UTF_8).length < MINIMUM_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "APP_JWT_SECRET must be at least 32 bytes for HS256");
        }
        if (ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("app.auth.jwt.ttl must be positive");
        }
        secret = trimmedSecret;
    }

    /** The signing key, derived from the configured secret. */
    public SecretKey secretKey() {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Override
    public String toString() {
        // Never print the secret through a record's generated toString.
        return "JwtProperties[ttl=" + ttl + ", issuer=" + issuer + "]";
    }
}
