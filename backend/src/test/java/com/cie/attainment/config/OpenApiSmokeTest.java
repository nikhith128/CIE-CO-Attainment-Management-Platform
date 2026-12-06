package com.cie.attainment.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Verifies the generated OpenAPI specification exposes every Member 1 endpoint and excludes
 * out-of-scope Member 2–4 calculation/marks/survey/action-plan endpoints.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OpenApiSmokeTest {

    @Autowired
    private TestRestTemplate rest;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Test
    void openApiPublishesAllMember1PathsAndNoCalculationPaths() {
        ResponseEntity<JsonNode> response = rest.getForEntity("/v3/api-docs", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode pathsNode = response.getBody().path("paths");
        List<String> paths = new ArrayList<>();
        pathsNode.fieldNames().forEachRemaining(paths::add);

        assertThat(paths).containsExactlyInAnyOrder(
                "/api/auth/login",
                "/api/auth/logout",
                "/api/me",
                "/api/departments",
                "/api/academic-years",
                "/api/semesters",
                "/api/sections",
                "/api/courses",
                "/api/courses/{courseId}",
                "/api/courses/{courseId}/faculty",
                "/api/courses/{courseId}/faculty/{userId}",
                "/api/courses/{courseId}/cos",
                "/api/courses/{courseId}/cos/reorder",
                "/api/calculation-policies",
                "/api/calculation-policies/{policyId}",
                "/api/calculation-policies/{policyId}/validate",
                "/api/calculation-policies/{policyId}/approve",
                "/api/calculation-policies/{policyId}/activate",
                "/api/calculation-policies/{policyId}/retire");

        assertThat(paths).noneMatch(path ->
                path.contains("calculations")
                        || path.contains("attainment")
                        || path.contains("marks")
                        || path.contains("surveys")
                        || path.contains("action-plans"));
    }
}
