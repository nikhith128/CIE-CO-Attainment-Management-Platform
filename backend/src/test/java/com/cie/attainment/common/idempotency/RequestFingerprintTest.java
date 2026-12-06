package com.cie.attainment.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class RequestFingerprintTest {

    @Test
    void isStableForTheSameRequest() {
        MockHttpServletRequest first = request("POST", "/api/courses", "a=1", "{\"code\":\"CS101\"}");
        MockHttpServletRequest second = request("POST", "/api/courses", "a=1", "{\"code\":\"CS101\"}");

        assertThat(RequestFingerprint.of(first, first.getContentAsByteArray()))
                .isEqualTo(RequestFingerprint.of(second, second.getContentAsByteArray()));
    }

    @Test
    void changesWhenTheBodyChanges() {
        MockHttpServletRequest first = request("POST", "/api/courses", null, "{\"code\":\"CS101\"}");
        MockHttpServletRequest second = request("POST", "/api/courses", null, "{\"code\":\"CS102\"}");

        assertThat(RequestFingerprint.of(first, first.getContentAsByteArray()))
                .isNotEqualTo(RequestFingerprint.of(second, second.getContentAsByteArray()));
    }

    @Test
    void changesWhenTheMethodPathOrQueryChanges() {
        byte[] body = new byte[0];
        String baseline = RequestFingerprint.of(request("POST", "/api/courses", null, null), body);

        assertThat(RequestFingerprint.of(request("PUT", "/api/courses", null, null), body))
                .isNotEqualTo(baseline);
        assertThat(RequestFingerprint.of(request("POST", "/api/departments", null, null), body))
                .isNotEqualTo(baseline);
        assertThat(RequestFingerprint.of(request("POST", "/api/courses", "a=1", null), body))
                .isNotEqualTo(baseline);
    }

    @Test
    void toleratesANullBodyAndQueryString() {
        MockHttpServletRequest request = request("DELETE", "/api/courses/1", null, null);

        assertThat(RequestFingerprint.of(request, null)).hasSize(64);
    }

    private static MockHttpServletRequest request(
            String method, String path, String query, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setQueryString(query);
        if (body != null) {
            request.setContent(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return request;
    }
}
