package com.cie.attainment.common.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.common.error.ValidationException;
import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    @Test
    void requiredTrimsWhitespaceAndRejectsNullOrBlank() {
        assertThat(TextNormalizer.required("  Computer Science  ", "name"))
                .isEqualTo("Computer Science");

        assertThatThrownBy(() -> TextNormalizer.required(null, "name"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name");

        assertThatThrownBy(() -> TextNormalizer.required("   ", "name"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void codeNormalizesToUpperCaseAndEnforcesMaxLength() {
        assertThat(TextNormalizer.code("  cs101  ", "code")).isEqualTo("CS101");

        String tooLong = "A".repeat(41);
        assertThatThrownBy(() -> TextNormalizer.code(tooLong, "code"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("40");
    }
}
