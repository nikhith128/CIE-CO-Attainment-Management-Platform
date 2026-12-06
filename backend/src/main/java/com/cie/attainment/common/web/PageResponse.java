package com.cie.attainment.common.web;

import com.cie.attainment.common.correlation.CorrelationId;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Collection response payload: {@code data} plus a {@code page} block plus request metadata.
 *
 * <p>Field names follow {@code docs/10-API-DOCUMENTATION.md} §4.2. Pages are zero-based, and the
 * metadata always carries the correlation ID and a UTC timestamp so a response can be traced back to
 * its request.</p>
 *
 * <pre>
 * {
 *   "data": [ ],
 *   "page": { "page": 0, "size": 25, "totalElements": 57, "totalPages": 3, "first": true, "last": false },
 *   "meta": { "correlationId": "...", "timestamp": "2026-12-06T10:15:30Z" }
 * }
 * </pre>
 */
public record PageResponse<T>(
        List<T> data,
        PageMeta page,
        Meta meta) {

    public PageResponse {
        data = data == null ? List.of() : List.copyOf(data);
    }

    /** The page block of a collection response. */
    public record PageMeta(
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last) {
    }

    /** Request metadata attached to a collection response. */
    public record Meta(
            String correlationId,
            Instant timestamp) {
    }

    /** Adapts a Spring Data page, keeping the API independent of Spring Data types. */
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                new PageMeta(
                        page.getNumber(),
                        page.getSize(),
                        page.getTotalElements(),
                        page.getTotalPages(),
                        page.isFirst(),
                        page.isLast()),
                new Meta(CorrelationId.current(), Instant.now()));
    }
}
