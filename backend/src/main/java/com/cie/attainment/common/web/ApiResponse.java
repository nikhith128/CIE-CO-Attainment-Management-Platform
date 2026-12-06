package com.cie.attainment.common.web;

import com.cie.attainment.common.correlation.CorrelationId;
import java.time.Instant;

/**
 * Single-resource response envelope: {@code data} plus request metadata.
 *
 * <p>Field names follow {@code docs/10-API-DOCUMENTATION.md} §2.4 and reuse the same {@code meta}
 * shape as {@link PageResponse}, so a client parses one metadata block for both single and
 * collection responses.</p>
 *
 * <pre>
 * {
 *   "data": { },
 *   "meta": { "correlationId": "...", "timestamp": "2026-12-06T10:15:30Z" }
 * }
 * </pre>
 */
public record ApiResponse<T>(T data, PageResponse.Meta meta) {

    /** Wraps a payload with the correlation ID and timestamp of the current request. */
    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(
                data, new PageResponse.Meta(CorrelationId.current(), Instant.now()));
    }
}
