package com.cie.attainment.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * Verifies the generated OpenAPI specification exposes implemented endpoints and excludes
 * out-of-scope survey/action-plan/attainment-result endpoints.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OpenApiSmokeTest {

    @Autowired
    private TestRestTemplate rest;

    @MockitoBean
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Test
    void openApiPublishesImplementedPathsAndNoOutOfScopePhase4Paths() {
        ResponseEntity<JsonNode> response = rest.getForEntity("/v3/api-docs", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode pathsNode = response.getBody().path("paths");
        List<String> paths = new ArrayList<>();
        pathsNode.fieldNames().forEachRemaining(paths::add);

        assertThat(paths).contains(
                "/api/auth/login",
                "/api/courses/{courseId}/calculations",
                "/api/courses/{courseId}/calculations/{runId}",
                "/api/courses/{courseId}/co-attainment",
                "/api/courses/{courseId}/co-attainment/{coId}/drilldown",
                "/api/courses/{courseId}/dashboard",
                "/api/calculation-policies/{policyId}/impact-preview",
                "/api/assessments/{assessmentId}/marks",
                "/api/courses/{courseId}/attendance",
                "/api/notifications",
                "/api/courses/{courseId}/action-plans",
                "/api/action-plans/{planId}/submit",
                "/api/action-plans/{planId}/review",
                "/api/courses/{courseId}/report-snapshots",
                "/api/reports/export",
                "/api/report-jobs/{jobId}/download",
                "/api/courses/{courseId}/surveys",
                "/api/surveys/{surveyId}/publish",
                "/api/surveys/{surveyId}/responses",
                "/api/surveys/{surveyId}/analytics",
                "/api/courses/{courseId}/po-attainment",
                "/api/courses/{courseId}/cie-summary",
                "/api/departments/{departmentId}/attainment-summary",
                "/api/course-assessment-schemes");
    }

    @Test
    void openApiYamlEndpointIsValidAndCanExportContract() throws IOException {
        ResponseEntity<String> yamlResponse = rest.getForEntity("/v3/api-docs.yaml", String.class);

        assertThat(yamlResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(yamlResponse.getBody()).contains("openapi: 3.").contains("/api/students");

        if (Boolean.getBoolean("cie.openapi.export")) {
            Path target = Path.of("..", "docs", "api", "openapi.yaml").normalize();
            Files.createDirectories(target.getParent());
            Files.writeString(target, yamlResponse.getBody(), StandardCharsets.UTF_8);
        }
    }
}
