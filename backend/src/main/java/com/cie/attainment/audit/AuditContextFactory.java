package com.cie.attainment.audit;

import com.cie.attainment.common.correlation.CorrelationId;
import com.cie.attainment.common.security.AuthenticatedActor;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Builds the {@link AuditContext} for the current request.
 *
 * <p>Reads the actor from the security context when the principal implements
 * {@link AuthenticatedActor}, and the network metadata from the current servlet request. Outside a
 * request (jobs, tests) every value is {@code null}, which the schema permits.</p>
 */
@Component
public class AuditContextFactory {

    private static final int USER_AGENT_MAX_LENGTH = 512;

    public AuditContext current() {
        HttpServletRequest request = currentRequest();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        UUID userId = null;
        UUID institutionId = null;
        if (authentication != null
                && authentication.getPrincipal() instanceof AuthenticatedActor actor) {
            userId = actor.userId();
            institutionId = actor.institutionId();
        }

        if (request == null) {
            return new AuditContext(institutionId, userId, null, null, CorrelationId.current());
        }

        return new AuditContext(
                institutionId,
                userId,
                AuditIpAddress.normalize(request.getRemoteAddr()),
                truncate(request.getHeader(HttpHeaders.USER_AGENT)),
                CorrelationId.of(request));
    }

    /**
     * The current request's network metadata with an explicit actor.
     *
     * <p>Sign-in and bootstrap act for a user who is not yet in the security context. The actor is
     * supplied by the caller; everything else still comes from the request.</p>
     */
    public AuditContext forActor(UUID institutionId, UUID userId) {
        AuditContext request = current();
        return new AuditContext(
                institutionId,
                userId,
                request.ipAddress(),
                request.userAgent(),
                request.requestId());
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private static String truncate(String value) {
        if (value == null || value.length() <= USER_AGENT_MAX_LENGTH) {
            return value;
        }
        return value.substring(0, USER_AGENT_MAX_LENGTH);
    }
}
