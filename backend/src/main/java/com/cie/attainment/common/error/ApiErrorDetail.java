package com.cie.attainment.common.error;

/**
 * Field- or row-level error detail inside an {@link ApiError}.
 *
 * <p>{@code rejectedValue} echoes the offending input so the client can highlight it. Callers must
 * never place student personal data in it; use the field name and a safe message instead.</p>
 *
 * <p>Source: {@code docs/10-API-DOCUMENTATION.md} §3.1.</p>
 */
public record ApiErrorDetail(
        String field,
        String code,
        String message,
        Object rejectedValue) {
}
