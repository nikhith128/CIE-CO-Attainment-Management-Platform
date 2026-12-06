package com.cie.attainment.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditPayloadSanitizerTest {

    private final AuditPayloadSanitizer sanitizer = new AuditPayloadSanitizer();

    @Test
    void redactsCredentialsInAnyCasingOrSeparator() {
        Map<String, Object> sanitized = sanitizer.sanitize(Map.of(
                "password", "p1",
                "password_hash", "p2",
                "passwordHash", "p3",
                "access-token", "p4",
                "MFA_SECRET", "p5"));

        assertThat(sanitized.values()).containsOnly(AuditPayloadSanitizer.REDACTED);
    }

    @Test
    void keepsOrdinaryBusinessFields() {
        Map<String, Object> sanitized = sanitizer.sanitize(Map.of(
                "code", "CS101",
                "name", "Object Oriented Programming",
                "credits", 4));

        assertThat(sanitized).containsEntry("code", "CS101");
        assertThat(sanitized).containsEntry("credits", 4);
    }

    @Test
    void redactsNestedValuesInMapsAndCollections() {
        Map<String, Object> sanitized = sanitizer.sanitize(Map.of(
                "course", Map.of("code", "CS101", "jwtSecret", "s3cr3t"),
                "logins", List.of(Map.of("token", "abc", "ip", "10.0.0.1"))));

        @SuppressWarnings("unchecked")
        Map<String, Object> course = (Map<String, Object>) sanitized.get("course");
        assertThat(course).containsEntry("jwtSecret", AuditPayloadSanitizer.REDACTED);
        assertThat(course).containsEntry("code", "CS101");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> logins = (List<Map<String, Object>>) sanitized.get("logins");
        assertThat(logins.getFirst()).containsEntry("token", AuditPayloadSanitizer.REDACTED);
        assertThat(logins.getFirst()).containsEntry("ip", "10.0.0.1");
    }

    @Test
    void returnsNullForANullPayload() {
        assertThat(sanitizer.sanitize(null)).isNull();
    }
}
