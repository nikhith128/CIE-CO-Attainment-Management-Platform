package com.cie.attainment.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class IdempotencyPropertiesTest {

    @Test
    void defaultsToADayAndNoRequiredPaths() {
        IdempotencyProperties properties = new IdempotencyProperties(null, null);

        assertThat(properties.ttl()).isEqualTo(Duration.ofHours(24));
        assertThat(properties.requiredPaths()).isEmpty();
    }

    @Test
    void rejectsANonPositiveTtl() {
        assertThatThrownBy(() -> new IdempotencyProperties(Duration.ZERO, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyProperties(Duration.ofMinutes(-1), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copiesRequiredPathsImmutably() {
        IdempotencyProperties properties = new IdempotencyProperties(
                Duration.ofHours(1), List.of("/api/imports/**"));

        assertThat(properties.requiredPaths()).containsExactly("/api/imports/**");
    }
}
