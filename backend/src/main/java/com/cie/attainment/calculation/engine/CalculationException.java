package com.cie.attainment.calculation.engine;

import java.util.Objects;

/**
 * Pure domain exception thrown by the deterministic calculation engine on invalid policy,
 * invalid academic input, or fail-closed unresolved calculation state.
 */
public class CalculationException extends RuntimeException {

    private final CalculationErrorCode errorCode;
    private final String field;

    public CalculationException(CalculationErrorCode errorCode, String message) {
        this(errorCode, null, message);
    }

    public CalculationException(CalculationErrorCode errorCode, String field, String message) {
        super(Objects.requireNonNull(message, "message is required"));
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode is required");
        this.field = field;
    }

    public CalculationErrorCode errorCode() {
        return errorCode;
    }

    public String field() {
        return field;
    }
}
