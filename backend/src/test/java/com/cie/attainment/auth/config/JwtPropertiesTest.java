package com.cie.attainment.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef0123456789";

    @Test
    void rejectsAMissingSecret() {
        assertThatThrownBy(() -> new JwtProperties("  ", Duration.ofMinutes(60), "issuer"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("APP_JWT_SECRET");
    }

    @Test
    void rejectsASecretShorterThan256Bits() {
        assertThatThrownBy(() -> new JwtProperties("short", Duration.ofMinutes(60), "issuer"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void appliesTheDocumentedDefaults() {
        JwtProperties properties = new JwtProperties(SECRET, null, null);

        assertThat(properties.ttl()).isEqualTo(Duration.ofMinutes(60));
        assertThat(properties.issuer()).isEqualTo("cie-attainment");
    }

    @Test
    void rejectsANonPositiveTtl() {
        assertThatThrownBy(() -> new JwtProperties(SECRET, Duration.ZERO, "issuer"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ttl");
    }

    @Test
    void neverPrintsTheSecret() {
        JwtProperties properties = new JwtProperties(SECRET, Duration.ofMinutes(60), "issuer");

        assertThat(properties.toString())
                .doesNotContain(SECRET)
                .contains("issuer");
    }
}
