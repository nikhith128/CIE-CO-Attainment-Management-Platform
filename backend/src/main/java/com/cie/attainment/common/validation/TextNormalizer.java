package com.cie.attainment.common.validation;

import com.cie.attainment.common.error.ValidationException;
import java.util.Locale;

/**
 * Normalisation for names and codes shared by the setup services.
 *
 * <p>Bean Validation runs at the HTTP boundary, but a service may also be called from a job or
 * another service. These helpers enforce the same invariants and normalise values the way the
 * database constraints expect ({@code code = upper(btrim(code))}).</p>
 */
public final class TextNormalizer {

    private static final int MAX_CODE_LENGTH = 40;

    private TextNormalizer() {
    }

    /** Trimmed text that must not be blank. */
    public static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, field + " must not be blank.");
        }
        return value.strip();
    }

    /** Trimmed text, or {@code null} when null or blank. */
    public static String optional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    /** Trimmed, upper-case code as required by the {@code ck_*_code} constraints. */
    public static String code(String value, String field) {
        String trimmed = required(value, field).toUpperCase(Locale.ROOT);
        if (trimmed.length() > MAX_CODE_LENGTH) {
            throw new ValidationException(
                    field, field + " must be at most " + MAX_CODE_LENGTH + " characters.");
        }
        return trimmed;
    }
}
