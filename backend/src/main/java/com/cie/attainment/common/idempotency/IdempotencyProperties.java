package com.cie.attainment.common.idempotency;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Idempotency settings.
 *
 * @param ttl           how long a key is retained before it may be reused
 * @param requiredPaths Ant-style request paths where a mutating request must send an
 *                      {@code Idempotency-Key}; empty by default. Import, export and bulk-save
 *                      endpoints added by later members opt in through configuration.
 */
@ConfigurationProperties(prefix = "app.idempotency")
public record IdempotencyProperties(Duration ttl, List<String> requiredPaths) {

    public IdempotencyProperties {
        ttl = ttl == null ? Duration.ofHours(24) : ttl;
        requiredPaths = requiredPaths == null ? List.of() : List.copyOf(requiredPaths);
        if (ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("app.idempotency.ttl must be positive");
        }
    }
}
