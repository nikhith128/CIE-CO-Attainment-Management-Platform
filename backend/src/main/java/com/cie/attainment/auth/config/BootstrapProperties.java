package com.cie.attainment.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * One-time first-administrator bootstrap, driven entirely by environment variables.
 *
 * <p>Disabled unless {@code admin-email} and {@code admin-password} are set. When enabled, the
 * institution is created if its code does not exist, the institution defaults are seeded once, and a
 * {@code SYSTEM_ADMIN} user is created. An existing user is never modified or promoted; the
 * bootstrap only reports it and stops, so a deployment cannot silently reset a password.</p>
 *
 * <p>Password policy is {@code [PENDING]} in the documentation. A minimum of 12 characters is
 * enforced here as a technical guard for this one credential; it is not an academic rule and will be
 * replaced when the password policy is approved.</p>
 */
@ConfigurationProperties(prefix = "app.bootstrap")
public record BootstrapProperties(
        String institutionCode,
        String institutionName,
        String adminEmail,
        String adminPassword,
        String adminName) {

    private static final int MINIMUM_PASSWORD_LENGTH = 12;

    public BootstrapProperties {
        adminName = adminName == null || adminName.isBlank()
                ? "System Administrator"
                : adminName.trim();
    }

    /** Whether a bootstrap administrator was requested. */
    public boolean enabled() {
        return notBlank(adminEmail) && notBlank(adminPassword);
    }

    public String normalizedEmail() {
        return adminEmail == null ? null : adminEmail.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public String normalizedInstitutionCode() {
        return institutionCode == null ? null : institutionCode.trim().toUpperCase(java.util.Locale.ROOT);
    }

    /** Validates the values that are only meaningful when bootstrap is enabled. */
    public void validateWhenEnabled() {
        if (!enabled()) {
            return;
        }
        if (!notBlank(institutionCode)) {
            throw new IllegalArgumentException(
                    "APP_BOOTSTRAP_INSTITUTION_CODE is required when bootstrap is enabled");
        }
        if (!notBlank(institutionName)) {
            throw new IllegalArgumentException(
                    "APP_BOOTSTRAP_INSTITUTION_NAME is required when bootstrap is enabled");
        }
        if (adminPassword.trim().length() < MINIMUM_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "APP_BOOTSTRAP_ADMIN_PASSWORD must be at least " + MINIMUM_PASSWORD_LENGTH
                            + " characters");
        }
        if (normalizedEmail() == null || !normalizedEmail().contains("@")) {
            throw new IllegalArgumentException("APP_BOOTSTRAP_ADMIN_EMAIL must be a valid email");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
