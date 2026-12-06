package com.cie.attainment.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cie.attainment.common.correlation.CorrelationId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SecurityDefaultsTest {

    @Autowired
    private TestRestTemplate rest;

    // The test profile has no DataSource; audit and idempotency beans only need the type.
    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Test
    void healthEndpointIsPublic() {
        ResponseEntity<String> response = rest.getForEntity("/actuator/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void openApiEndpointIsPublic() {
        ResponseEntity<String> response = rest.getForEntity("/v3/api-docs", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void unknownApiEndpointIsDeniedByDefault() {
        ResponseEntity<String> response = rest.getForEntity("/api/me", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void unauthenticatedResponseCarriesAGeneratedCorrelationId() {
        ResponseEntity<String> response = rest.getForEntity("/api/me", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getFirst(CorrelationId.HEADER)).isNotBlank();
    }

    @Test
    void clientSuppliedCorrelationIdIsEchoed() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(CorrelationId.HEADER, "client-correlation-123");

        ResponseEntity<String> response = rest.exchange(
                "/api/me", HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getFirst(CorrelationId.HEADER))
                .isEqualTo("client-correlation-123");
    }

    @Test
    void securityResponseHeadersAreApplied() {
        ResponseEntity<String> response = rest.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeaders().getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.getHeaders().getFirst("Referrer-Policy")).isEqualTo("no-referrer");
    }
}
