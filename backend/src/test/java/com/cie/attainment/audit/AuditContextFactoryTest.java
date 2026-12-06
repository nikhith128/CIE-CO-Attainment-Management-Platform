package com.cie.attainment.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.cie.attainment.common.correlation.CorrelationId;
import com.cie.attainment.common.security.AuthenticatedActor;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class AuditContextFactoryTest {

    private final AuditContextFactory factory = new AuditContextFactory();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void readsTheActorAndTheNetworkMetadata() {
        UUID userId = UUID.randomUUID();
        UUID institutionId = UUID.randomUUID();
        authenticateAs(userId, institutionId);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/courses");
        request.setRemoteAddr("192.168.1.10");
        request.addHeader(HttpHeaders.USER_AGENT, "JUnit-Agent");
        request.setAttribute(CorrelationId.REQUEST_ATTRIBUTE, "corr-123");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        AuditContext context = factory.current();

        assertThat(context.userId()).isEqualTo(userId);
        assertThat(context.institutionId()).isEqualTo(institutionId);
        assertThat(context.ipAddress()).isEqualTo("192.168.1.10");
        assertThat(context.userAgent()).isEqualTo("JUnit-Agent");
        assertThat(context.requestId()).isEqualTo("corr-123");
    }

    @Test
    void ignoresForwardedForUntilATrustedProxyListExists() {
        authenticateAs(UUID.randomUUID(), UUID.randomUUID());

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/courses");
        request.setRemoteAddr("192.168.1.10");
        request.addHeader("X-Forwarded-For", "203.0.113.9");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(factory.current().ipAddress()).isEqualTo("192.168.1.10");
    }

    @Test
    void truncatesAnOversizedUserAgent() {
        authenticateAs(UUID.randomUUID(), UUID.randomUUID());

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/courses");
        request.addHeader(HttpHeaders.USER_AGENT, "x".repeat(2000));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(factory.current().userAgent()).hasSize(512);
    }

    @Test
    void returnsNullsOutsideARequestAndWithoutAPrincipal() {
        AuditContext context = factory.current();

        assertThat(context.userId()).isNull();
        assertThat(context.institutionId()).isNull();
        assertThat(context.ipAddress()).isNull();
        assertThat(context.userAgent()).isNull();
    }

    private static void authenticateAs(UUID userId, UUID institutionId) {
        AuthenticatedActor actor = new TestActor(userId, institutionId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, null, List.of()));
    }

    private record TestActor(UUID userId, UUID institutionId) implements AuthenticatedActor {
    }
}
