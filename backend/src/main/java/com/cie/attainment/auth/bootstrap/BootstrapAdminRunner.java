package com.cie.attainment.auth.bootstrap;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditContext;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.config.BootstrapProperties;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first {@code SYSTEM_ADMIN} from environment variables when none exists.
 *
 * <p>Runs once at startup, inside a transaction, and is idempotent:</p>
 * <ol>
 *   <li>the institution is created when its code is unknown; institution defaults are seeded with
 *       the {@code seed_institution_defaults} function from {@code V10};</li>
 *   <li>the administrator is created only when no user with that email exists; an existing user is
 *       never modified or promoted, so a deployment cannot silently reset a password or escalate an
 *       account;</li>
 *   <li>a {@code GLOBAL} {@code SYSTEM_ADMIN} grant is added for the new user.</li>
 * </ol>
 *
 * <p>Disabled unless both the email and password variables are set. The password policy is
 * {@code [PENDING]}; the 12-character minimum in {@link BootstrapProperties} is only a guard against
 * shipping an empty credential.</p>
 */
@Component
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final BootstrapProperties properties;
    private final NamedParameterJdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public BootstrapAdminRunner(
            BootstrapProperties properties,
            NamedParameterJdbcTemplate jdbc,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.properties = properties;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            log.debug("First-administrator bootstrap is not configured; skipping");
            return;
        }
        properties.validateWhenEnabled();

        UUID institutionId = ensureInstitution();
        seedInstitutionDefaults(institutionId);
        createAdministratorIfAbsent(institutionId);
    }

    private UUID ensureInstitution() {
        String code = properties.normalizedInstitutionCode();
        List<UUID> existing = jdbc.query(
                "SELECT id FROM institutions WHERE code = :code AND deleted_at IS NULL",
                Map.of("code", code),
                (resultSet, rowNumber) -> resultSet.getObject(1, UUID.class));
        if (!existing.isEmpty()) {
            return existing.get(0);
        }

        UUID institutionId = jdbc.queryForObject(
                "INSERT INTO institutions (name, code) VALUES (:name, :code) RETURNING id",
                new MapSqlParameterSource()
                        .addValue("name", properties.institutionName().trim())
                        .addValue("code", code),
                (resultSet, rowNumber) -> resultSet.getObject(1, UUID.class));
        log.info("Created the bootstrap institution");
        return institutionId;
    }

    private void seedInstitutionDefaults(UUID institutionId) {
        jdbc.query(
                "SELECT seed_institution_defaults(:institutionId)",
                Map.of("institutionId", institutionId),
                resultSet -> {
                    // The function returns void; the row exists only to execute it.
                });
    }

    private void createAdministratorIfAbsent(UUID institutionId) {
        String email = properties.normalizedEmail();
        List<UUID> existing = jdbc.query(
                "SELECT id FROM users WHERE email = :email AND deleted_at IS NULL",
                Map.of("email", email),
                (resultSet, rowNumber) -> resultSet.getObject(1, UUID.class));
        if (!existing.isEmpty()) {
            log.warn("A bootstrap administrator already exists; the account was left unchanged");
            return;
        }

        UUID roleId = findSystemAdminRole();
        UUID userId = jdbc.queryForObject(
                """
                INSERT INTO users (institution_id, full_name, email, password_hash, status)
                VALUES (:institutionId, :fullName, :email, :passwordHash, 'ACTIVE')
                RETURNING id
                """,
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("fullName", properties.adminName())
                        .addValue("email", email)
                        .addValue("passwordHash", passwordEncoder.encode(properties.adminPassword())),
                (resultSet, rowNumber) -> resultSet.getObject(1, UUID.class));

        jdbc.update(
                """
                INSERT INTO user_role (user_id, role_id, scope_type)
                VALUES (:userId, :roleId, 'GLOBAL')
                """,
                new MapSqlParameterSource()
                        .addValue("userId", userId)
                        .addValue("roleId", roleId));

        auditService.record(
                new AuditContext(institutionId, null, null, null, null),
                AuditAction.INSERT,
                "users",
                userId,
                null,
                Map.of("email", email, "status", "ACTIVE", "role", "SYSTEM_ADMIN"),
                "First administrator created from environment variables");

        log.info("Created the bootstrap System Administrator");
    }

    private UUID findSystemAdminRole() {
        List<UUID> roles = jdbc.query(
                "SELECT id FROM roles WHERE name = 'SYSTEM_ADMIN' AND deleted_at IS NULL",
                Map.of(),
                (resultSet, rowNumber) -> resultSet.getObject(1, UUID.class));
        if (roles.isEmpty()) {
            throw new IllegalStateException(
                    "The SYSTEM_ADMIN role is missing; run the database migrations before bootstrapping");
        }
        return roles.get(0);
    }
}
