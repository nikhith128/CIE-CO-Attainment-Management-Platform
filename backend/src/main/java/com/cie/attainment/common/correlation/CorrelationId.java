package com.cie.attainment.common.correlation;

import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;
import org.slf4j.MDC;

/**
 * Correlation ID contract shared by the filter, the error envelope and structured logs.
 *
 * <p>A client-supplied ID is accepted only when it matches {@link #ALLOWED_FORMAT}; anything else is
 * replaced with a generated UUID. This prevents header, log and response injection.</p>
 */
public final class CorrelationId {

    /** Request and response header carrying the correlation ID. */
    public static final String HEADER = "X-Correlation-Id";

    /** Request attribute holding the resolved ID for the current request. */
    public static final String REQUEST_ATTRIBUTE = CorrelationId.class.getName() + ".value";

    /** MDC key used by the logging pattern. */
    public static final String MDC_KEY = "correlationId";

    private static final Pattern ALLOWED_FORMAT = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    private CorrelationId() {
    }

    /** The correlation ID bound to the current thread, or {@code null} outside a request. */
    public static String current() {
        return MDC.get(MDC_KEY);
    }

    /** The ID resolved for a request: the request attribute first, then the MDC. */
    public static String of(HttpServletRequest request) {
        Object attribute = request.getAttribute(REQUEST_ATTRIBUTE);
        if (attribute instanceof String value && !value.isBlank()) {
            return value;
        }
        return current();
    }

    /** Whether a client-supplied value is safe to echo and log. */
    public static boolean isAcceptable(String value) {
        return value != null && ALLOWED_FORMAT.matcher(value).matches();
    }
}
