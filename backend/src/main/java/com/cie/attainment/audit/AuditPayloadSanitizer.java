package com.cie.attainment.audit;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Removes credentials from audit payloads before they are written to {@code audit_logs}.
 *
 * <p>Audit rows are readable by administrators and exported, so a password hash, token or MFA
 * secret must never be copied into {@code before_values}/{@code after_values}. Matching is
 * case-insensitive and ignores {@code _} and {@code -}.</p>
 */
@Component
public class AuditPayloadSanitizer {

    static final String REDACTED = "[REDACTED]";

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password",
            "passwordhash",
            "passworddigest",
            "token",
            "accesstoken",
            "refreshtoken",
            "idtoken",
            "authorization",
            "secret",
            "jwtsecret",
            "clientsecret",
            "mfasecret",
            "totpsecret",
            "recoverycode",
            "recoverycodes",
            "apikey",
            "privatekey");

    /**
     * Returns a sanitized copy, or {@code null} when the payload is {@code null}.
     * Nested maps and collections are sanitized recursively.
     */
    public Map<String, Object> sanitize(Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        payload.forEach((key, value) -> sanitized.put(
                key, isSensitive(key) ? REDACTED : sanitizeValue(value)));
        return sanitized;
    }

    private static Object sanitizeValue(Object value) {
        if (value instanceof Map<?, ?> nested) {
            Map<String, Object> converted = new LinkedHashMap<>();
            nested.forEach((key, nestedValue) -> converted.put(
                    String.valueOf(key),
                    isSensitive(String.valueOf(key)) ? REDACTED : sanitizeValue(nestedValue)));
            return converted;
        }
        if (value instanceof Collection<?> collection) {
            List<Object> converted = collection.stream()
                    .map(AuditPayloadSanitizer::sanitizeValue)
                    .toList();
            return converted;
        }
        return value;
    }

    static boolean isSensitive(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.toLowerCase().replace("_", "").replace("-", "");
        return SENSITIVE_KEYS.contains(normalized);
    }
}
