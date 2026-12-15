package com.cie.attainment.excel;

/** Neutralizes leading spreadsheet formula characters (`AGENTS.md` §12, `docs/10` §6.6). */
public final class SpreadsheetSanitizer {

    private SpreadsheetSanitizer() {
    }

    public static String sanitizeCellText(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    public static String sanitizeFilename(String rawName, String fallback) {
        if (rawName == null || rawName.isBlank()) {
            return fallback;
        }
        String cleaned = rawName.strip().replaceAll("[^A-Za-z0-9._-]+", "_");
        return cleaned.isBlank() ? fallback : cleaned;
    }
}
