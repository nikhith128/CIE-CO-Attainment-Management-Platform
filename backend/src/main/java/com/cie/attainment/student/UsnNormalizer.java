package com.cie.attainment.student;

import com.cie.attainment.common.error.ValidationException;
import java.util.Locale;

/**
 * Normalizes University Seat Numbers (USNs) consistently across manual entry and Excel imports
 * (FR-STU-002).
 *
 * <p>Matches {@code ck_students_usn CHECK (usn = upper(btrim(usn)) AND usn <> '')}: trims outer
 * whitespace, removes internal spaces, and upper-cases using {@link Locale#ROOT}.</p>
 */
public final class UsnNormalizer {

    private static final int MAX_USN_LENGTH = 40;

    private UsnNormalizer() {
    }

    public static String normalize(String rawUsn, String field) {
        if (rawUsn == null || rawUsn.isBlank()) {
            throw new ValidationException(field, field + " must not be blank.");
        }
        String normalized = rawUsn.strip().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new ValidationException(field, field + " must not be blank.");
        }
        if (normalized.length() > MAX_USN_LENGTH) {
            throw new ValidationException(
                    field, field + " must be at most " + MAX_USN_LENGTH + " characters.");
        }
        return normalized;
    }
}
