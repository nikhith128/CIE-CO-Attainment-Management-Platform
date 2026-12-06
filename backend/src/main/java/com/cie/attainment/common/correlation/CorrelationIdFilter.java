package com.cie.attainment.common.correlation;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolves the correlation ID for every request before anything else runs, including the security
 * filter chain, so even a {@code 401} carries it.
 *
 * <ul>
 *   <li>Uses a valid client {@code X-Correlation-Id} when supplied, otherwise generates a UUID.</li>
 *   <li>Echoes the ID on the response and exposes it as a request attribute for error responses.</li>
 *   <li>Binds it to the MDC key {@code correlationId} for structured logs and always clears it.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String correlationId = resolve(request.getHeader(CorrelationId.HEADER));

        request.setAttribute(CorrelationId.REQUEST_ATTRIBUTE, correlationId);
        response.setHeader(CorrelationId.HEADER, correlationId);
        MDC.put(CorrelationId.MDC_KEY, correlationId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }

    private static String resolve(String supplied) {
        return CorrelationId.isAcceptable(supplied) ? supplied : UUID.randomUUID().toString();
    }
}
