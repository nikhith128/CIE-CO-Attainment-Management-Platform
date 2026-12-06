package com.cie.attainment.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class BootstrapPropertiesTest {

    @Test
    void isDisabledWhenEmailOrPasswordIsMissing() {
        assertThat(new BootstrapProperties(
                "MIT", "My Institute", " ", "password-12345", null).enabled()).isFalse();
        assertThat(new BootstrapProperties(
                "MIT", "My Institute", "admin@example.edu", null, null).enabled()).isFalse();
        assertThat(new BootstrapProperties(
                null, null, null, null, null).enabled()).isFalse();
    }

    @Test
    void normalizesCodeEmailAndName() {
        BootstrapProperties properties = new BootstrapProperties(
                " mit ", "My Institute", " Admin@Example.EDU ", "password-12345", "  ");

        assertThat(properties.normalizedInstitutionCode()).isEqualTo("MIT");
        assertThat(properties.normalizedEmail()).isEqualTo("admin@example.edu");
        assertThat(properties.adminName()).isEqualTo("System Administrator");
        assertThat(properties.enabled()).isTrue();
    }

    @Test
    void validatesWhenEnabled() {
        assertThatCode(() -> new BootstrapProperties(
                "MIT", "My Institute", "admin@example.edu", "password-12345", null)
                .validateWhenEnabled()).doesNotThrowAnyException();
    }

    @Test
    void rejectsAMissingInstitutionCode() {
        assertThatThrownBy(() -> new BootstrapProperties(
                " ", "My Institute", "admin@example.edu", "password-12345", null)
                .validateWhenEnabled())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("INSTITUTION_CODE");
    }

    @Test
    void rejectsAShortPassword() {
        assertThatThrownBy(() -> new BootstrapProperties(
                "MIT", "My Institute", "admin@example.edu", "short", null)
                .validateWhenEnabled())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 12");
    }

    @Test
    void rejectsAnInvalidEmail() {
        assertThatThrownBy(() -> new BootstrapProperties(
                "MIT", "My Institute", "not-an-email", "password-12345", null)
                .validateWhenEnabled())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid email");
    }
}
