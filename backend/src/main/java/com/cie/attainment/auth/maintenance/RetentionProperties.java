package com.cie.attainment.auth.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Retention configuration for ephemeral security tables in {@code V12}. */
@Validated
@ConfigurationProperties(prefix = "app.retention")
public record RetentionProperties(
        boolean enabled,
        @NotBlank String cron,
        @NotNull Duration loginAttemptMaxAge) {

    public RetentionProperties {
        if (loginAttemptMaxAge != null && loginAttemptMaxAge.isNegative()) {
            throw new IllegalArgumentException("app.retention.login-attempt-max-age must not be negative");
        }
    }
}
