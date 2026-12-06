package com.cie.attainment.common.error;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Instant;
import java.util.List;

/**
 * The single error envelope returned by every API failure.
 *
 * <p>{@code timestamp} is a UTC instant, {@code status} is the HTTP status, {@code code} is a stable
 * {@link ErrorCode} name, and {@code correlationId} matches the {@code X-Correlation-Id} response
 * header. {@code details} is always present, possibly empty, so clients can rely on the key.</p>
 *
 * <p>The timestamp format is pinned to ISO-8601 UTC so the contract does not depend on the
 * {@code ObjectMapper} configuration of the caller.</p>
 *
 * <p>Source: {@code docs/10-API-DOCUMENTATION.md} §3.1.</p>
 */
public record ApiError(
        @JsonFormat(
                shape = JsonFormat.Shape.STRING,
                pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'",
                timezone = "UTC")
        Instant timestamp,
        int status,
        String code,
        String message,
        List<ApiErrorDetail> details,
        String correlationId,
        String path) {

    public ApiError {
        details = details == null ? List.of() : List.copyOf(details);
    }
}
