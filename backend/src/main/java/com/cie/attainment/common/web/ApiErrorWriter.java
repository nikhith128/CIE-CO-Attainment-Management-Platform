package com.cie.attainment.common.web;

import com.cie.attainment.common.correlation.CorrelationId;
import com.cie.attainment.common.error.ApiError;
import com.cie.attainment.common.error.ApiErrorDetail;
import com.cie.attainment.common.error.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/**
 * Writes the standard error envelope from places that are outside MVC, such as servlet filters and
 * the Spring Security entry point, where {@code @RestControllerAdvice} cannot help.
 *
 * <p>Uses the code's default HTTP status and the correlation ID already resolved for the request.</p>
 */
@Component
public class ApiErrorWriter {

    private final ObjectMapper objectMapper;

    public ApiErrorWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(
            HttpServletResponse response,
            HttpServletRequest request,
            ErrorCode code,
            String message,
            List<ApiErrorDetail> details) throws IOException {

        HttpStatus status = code.defaultStatus();
        ApiError error = new ApiError(
                Instant.now(),
                status.value(),
                code.name(),
                message,
                details == null ? List.of() : details,
                CorrelationId.of(request),
                request.getRequestURI());

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), error);
        response.flushBuffer();
    }
}
