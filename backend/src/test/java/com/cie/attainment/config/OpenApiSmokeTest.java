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
                "/api/auth/change-password",
                "/api/auth/password-reset/request",
                "/api/auth/password-reset/confirm",
                "/api/me",
                "/api/users",
                "/api/users/import",
                "/api/users/import/{jobId}/confirm",
                "/api/users/{userId}",
                "/api/users/{userId}/roles",
                "/api/users/{userId}/unlock",
                "/api/users/{userId}/password-reset",
                "/api/institutions",
                "/api/institutions/{institutionId}",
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
                "/api/courses/{courseId}/students",
                "/api/courses/{courseId}/students/import",
                "/api/courses/{courseId}/students/{enrollmentId}",
                "/api/import-jobs/{jobId}/confirm",
                "/api/jobs",
                "/api/jobs/{jobId}",
                "/api/jobs/{jobId}/cancel",
                "/api/students",
                "/api/students/{studentId}",
                "/api/program-outcomes",
                "/api/program-outcomes/{poId}",
                "/api/program-specific-outcomes",
                "/api/program-specific-outcomes/{psoId}",
                "/api/audit-logs",
                "/api/calculation-policies",
                "/api/calculation-policies/{policyId}",
                "/api/calculation-policies/{policyId}/validate",
                "/api/calculation-policies/{policyId}/approve",
                "/api/calculation-policies/{policyId}/activate",
                "/api/calculation-policies/{policyId}/retire",
                "/api/assessment-templates",
                "/api/courses/{courseId}/assessments",
                "/api/assessments/{assessmentId}",
                "/api/assessments/{assessmentId}/choice-groups",
                "/api/assessments/{assessmentId}/questions",
                "/api/assessments/{assessmentId}/questions/{questionId}",
                "/api/assessments/{assessmentId}/co-mappings",
                "/api/assessments/{assessmentId}/publish",
                "/api/assessments/{assessmentId}/submit",
                "/api/assessments/{assessmentId}/lock",
                "/api/assessments/{assessmentId}/unlock",
                "/api/assessments/{assessmentId}/marks",
                "/api/assessments/{assessmentId}/marks/export",
                "/api/assessments/{assessmentId}/import",
                "/api/courses/{courseId}/attendance",
                "/api/courses/{courseId}/co-mappings",
                "/api/co-po-mappings");

        assertThat(paths).noneMatch(path ->
                path.contains("calculations")
                        || path.contains("attainment")
                        || path.contains("surveys")
                        || path.contains("action-plans"));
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
