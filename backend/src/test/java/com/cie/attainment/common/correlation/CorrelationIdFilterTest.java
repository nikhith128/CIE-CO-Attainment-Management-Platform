package com.cie.attainment.common.correlation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void clearMdc() {
        org.slf4j.MDC.clear();
    }

    @Test
    void keepsAValidClientCorrelationId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        request.addHeader(CorrelationId.HEADER, "client-correlation-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> insideChain = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> insideChain.set(CorrelationId.current()));

        assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo("client-correlation-123");
        assertThat(request.getAttribute(CorrelationId.REQUEST_ATTRIBUTE))
                .isEqualTo("client-correlation-123");
        assertThat(insideChain.get()).isEqualTo("client-correlation-123");
        assertThat(CorrelationId.current()).isNull();
    }

    @Test
    void generatesACorrelationIdWhenTheHeaderIsAbsent() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertThat(response.getHeader(CorrelationId.HEADER)).matches(UUID_PATTERN);
    }

    @Test
    void replacesAnUnsafeClientCorrelationId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        request.addHeader(CorrelationId.HEADER, "short");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertThat(response.getHeader(CorrelationId.HEADER))
                .isNotEqualTo("short")
                .matches(UUID_PATTERN);
    }

    @Test
    void rejectsValuesWithHeaderInjectionCharacters() {
        assertThat(CorrelationId.isAcceptable("valid-id-123")).isTrue();
        assertThat(CorrelationId.isAcceptable("bad id with spaces")).isFalse();
        assertThat(CorrelationId.isAcceptable("bad\r\nX-Evil: 1")).isFalse();
        assertThat(CorrelationId.isAcceptable("short")).isFalse();
        assertThat(CorrelationId.isAcceptable("a".repeat(65))).isFalse();
        assertThat(CorrelationId.isAcceptable(null)).isFalse();
    }
}
