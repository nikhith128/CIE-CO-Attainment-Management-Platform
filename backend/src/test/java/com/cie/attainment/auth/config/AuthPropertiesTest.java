package com.cie.attainment.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class AuthPropertiesTest {

    @Test
    void appliesLockoutDefaults() {
        AuthProperties properties = new AuthProperties(false, null);

        assertThat(properties.lockout().maxFailures()).isEqualTo(5);
        assertThat(properties.lockout().window()).isEqualTo(Duration.ofMinutes(15));
        assertThat(properties.lockout().duration()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void rejectsAFailureThresholdBelowOne() {
        assertThatThrownBy(() -> new AuthProperties.Lockout(0, Duration.ofMinutes(15), Duration.ofMinutes(15)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-failures");
    }

    @Test
    void rejectsANonPositiveWindowOrDuration() {
        assertThatThrownBy(() -> new AuthProperties.Lockout(5, Duration.ZERO, Duration.ofMinutes(15)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("window");

        assertThatThrownBy(() -> new AuthProperties.Lockout(5, Duration.ofMinutes(15), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duration");
    }
}
