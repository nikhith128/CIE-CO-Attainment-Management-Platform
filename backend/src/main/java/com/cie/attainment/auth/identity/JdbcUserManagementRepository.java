package com.cie.attainment.auth.identity;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation for user management and {@code user_role} administration. */
@Repository
public class JdbcUserManagementRepository implements UserManagementRepository {

    private static final String COLUMNS = """
            u.id, u.institution_id, u.department_id, u.full_name, u.email, u.phone,
            u.status, u.mfa_enabled, u.last_login_at, u.created_at, u.updated_at
            """;

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "u.id",
            "fullName", "u.full_name",
            "email", "u.email",
            "status", "u.status",
            "createdAt", "u.created_at",
            "updatedAt", "u.updated_at");

    private static final RowMapper<UserProfile> PROFILE_MAPPER = JdbcUserManagementRepository::mapProfile;
    private static final RowMapper<UserRoleGrantDetail> GRANT_MAPPER = JdbcUserManagementRepository::mapGrant;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcUserManagementRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<UserProfile> findPage(
            UUID institutionId,
            String search,
            RoleCode role,
            UUID departmentId,
            UserStatus status,
            Pageable pageable) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(
                " WHERE u.institution_id = :institutionId AND u.deleted_at IS NULL");

        if (search != null && !search.isBlank()) {
            params.addValue("search", "%" + search.trim().toLowerCase() + "%");
            where.append(" AND (lower(u.full_name) LIKE :search OR lower(u.email) LIKE :search)");
        }
        if (departmentId != null) {
            params.addValue("departmentId", departmentId);
            where.append(" AND u.department_id = :departmentId");
        }
        if (status != null) {
            params.addValue("status", status.name());
            where.append(" AND u.status = :status");
        }
        if (role != null) {
            params.addValue("roleCode", role.name());
            where.append("""
                     AND EXISTS (
                        SELECT 1
                          FROM user_role ur
                          JOIN roles r ON r.id = ur.role_id
                         WHERE ur.user_id = u.id
                           AND ur.revoked_at IS NULL
                           AND ur.deleted_at IS NULL
                           AND r.deleted_at IS NULL
                           AND r.name = :roleCode)""");
        }

        String sql = "SELECT " + COLUMNS + " FROM users u"
                + where
                + SqlSort.orderBy(pageable, SORT_COLUMNS)
                + " LIMIT :limit OFFSET :offset";

        List<UserProfile> rows = jdbc.query(sql, params, PROFILE_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*) FROM users u" + where, params, Long.class),
                0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<UserProfile> findById(UUID institutionId, UUID userId) {
        List<UserProfile> rows = jdbc.query(
                "SELECT " + COLUMNS + " FROM users u"
                        + " WHERE u.institution_id = :institutionId AND u.id = :userId"
                        + " AND u.deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("userId", userId),
                PROFILE_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsByEmail(UUID institutionId, String normalizedEmail) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM users"
                        + " WHERE institution_id = :institutionId AND email = :email"
                        + " AND deleted_at IS NULL)",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("email", normalizedEmail),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void insert(
            UUID id,
            UUID institutionId,
            UUID departmentId,
            String fullName,
            String normalizedEmail,
            String passwordHash,
            String phone,
            UserStatus status,
            UUID actorId) {
        jdbc.update(
                """
                INSERT INTO users (
                    id, institution_id, department_id, full_name, email,
                    password_hash, phone, status, updated_by)
                VALUES (
                    :id, :institutionId, :departmentId, :fullName, :email,
                    :passwordHash, :phone, :status, :updatedBy)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("institutionId", institutionId)
                        .addValue("departmentId", departmentId)
                        .addValue("fullName", fullName)
                        .addValue("email", normalizedEmail)
                        .addValue("passwordHash", passwordHash)
                        .addValue("phone", phone)
                        .addValue("status", status.name())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void update(
            UUID institutionId,
            UUID userId,
            UUID departmentId,
            String fullName,
            String phone,
            UserStatus status,
            UUID actorId) {
        jdbc.update(
                """
                UPDATE users
                   SET department_id = :departmentId,
                       full_name = :fullName,
                       phone = :phone,
                       status = :status,
                       updated_by = :updatedBy
                 WHERE institution_id = :institutionId
                   AND id = :userId
                   AND deleted_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("userId", userId)
                        .addValue("departmentId", departmentId)
                        .addValue("fullName", fullName)
                        .addValue("phone", phone)
                        .addValue("status", status.name())
                        .addValue("updatedBy", actorId));
    }

    @Override
    public void updatePasswordHash(UUID institutionId, UUID userId, String passwordHash, UUID actorId) {
        jdbc.update(
                """
                UPDATE users
                   SET password_hash = :passwordHash,
                       updated_by = :updatedBy
                 WHERE institution_id = :institutionId
                   AND id = :userId
                   AND deleted_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("userId", userId)
                        .addValue("passwordHash", passwordHash)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public List<UserRoleGrantDetail> findActiveGrants(UUID userId) {
        return jdbc.query(
                """
                SELECT ur.id, ur.user_id, r.name AS role_code, ur.scope_type,
                       ur.department_id, ur.course_id, ur.section_id, ur.assigned_at
                  FROM user_role ur
                  JOIN roles r ON r.id = ur.role_id
                 WHERE ur.user_id = :userId
                   AND ur.revoked_at IS NULL
                   AND ur.deleted_at IS NULL
                   AND r.deleted_at IS NULL
                 ORDER BY r.name, ur.scope_type, ur.assigned_at, ur.id
                """,
                new MapSqlParameterSource("userId", userId),
                GRANT_MAPPER);
    }

    @Override
    public Map<UUID, List<UserRoleGrantDetail>> findActiveGrantsForUsers(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<UserRoleGrantDetail> rows = jdbc.query(
                """
                SELECT ur.id, ur.user_id, r.name AS role_code, ur.scope_type,
                       ur.department_id, ur.course_id, ur.section_id, ur.assigned_at
                  FROM user_role ur
                  JOIN roles r ON r.id = ur.role_id
                 WHERE ur.user_id IN (:userIds)
                   AND ur.revoked_at IS NULL
                   AND ur.deleted_at IS NULL
                   AND r.deleted_at IS NULL
                 ORDER BY ur.user_id, r.name, ur.scope_type, ur.assigned_at, ur.id
                """,
                new MapSqlParameterSource("userIds", userIds),
                GRANT_MAPPER);

        Map<UUID, List<UserRoleGrantDetail>> grouped = new LinkedHashMap<>();
        for (UserRoleGrantDetail row : rows) {
            grouped.computeIfAbsent(row.userId(), ignored -> new ArrayList<>()).add(row);
        }
        return grouped;
    }

    @Override
    public Optional<UUID> findRoleIdByCode(RoleCode roleCode) {
        List<UUID> rows = jdbc.query(
                "SELECT id FROM roles WHERE name = :name AND deleted_at IS NULL",
                new MapSqlParameterSource("name", roleCode.name()),
                (rs, rowNum) -> rs.getObject("id", UUID.class));
        return rows.stream().findFirst();
    }

    @Override
    public void revokeAllActiveGrants(UUID userId, UUID actorId) {
        jdbc.update(
                """
                UPDATE user_role
                   SET revoked_at = now(),
                       updated_by = :updatedBy
                 WHERE user_id = :userId
                   AND revoked_at IS NULL
                   AND deleted_at IS NULL
                """,
                new MapSqlParameterSource("userId", userId).addValue("updatedBy", actorId));
    }

    @Override
    public void insertRoleGrant(
            UUID grantId,
            UUID userId,
            UUID roleId,
            ScopeType scopeType,
            UUID departmentId,
            UUID courseId,
            UUID sectionId,
            UUID actorId) {
        jdbc.update(
                """
                INSERT INTO user_role (
                    id, user_id, role_id, scope_type, department_id, course_id, section_id, updated_by)
                VALUES (
                    :id, :userId, :roleId, :scopeType, :departmentId, :courseId, :sectionId, :updatedBy)
                """,
                new MapSqlParameterSource()
                        .addValue("id", grantId)
                        .addValue("userId", userId)
                        .addValue("roleId", roleId)
                        .addValue("scopeType", scopeType.name())
                        .addValue("departmentId", departmentId)
                        .addValue("courseId", courseId)
                        .addValue("sectionId", sectionId)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public long countActiveGlobalAdminsExcluding(UUID institutionId, UUID excludedUserId) {
        Long count = jdbc.queryForObject(
                """
                SELECT count(DISTINCT u.id)
                  FROM users u
                  JOIN user_role ur ON ur.user_id = u.id
                  JOIN roles r ON r.id = ur.role_id
                 WHERE u.institution_id = :institutionId
                   AND u.id <> :excludedUserId
                   AND u.status = 'ACTIVE'
                   AND u.deleted_at IS NULL
                   AND ur.revoked_at IS NULL
                   AND ur.deleted_at IS NULL
                   AND ur.scope_type = 'GLOBAL'
                   AND r.deleted_at IS NULL
                   AND r.name = 'SYSTEM_ADMIN'
                """,
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("excludedUserId", excludedUserId),
                Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public boolean departmentExists(UUID institutionId, UUID departmentId) {
        Boolean exists = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1 FROM departments
                     WHERE id = :departmentId
                       AND institution_id = :institutionId
                       AND deleted_at IS NULL)
                """,
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("departmentId", departmentId),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean courseExists(UUID institutionId, UUID courseId) {
        Boolean exists = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                      FROM courses c
                      JOIN departments d ON d.id = c.department_id
                     WHERE c.id = :courseId
                       AND d.institution_id = :institutionId
                       AND c.deleted_at IS NULL
                       AND d.deleted_at IS NULL)
                """,
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("courseId", courseId),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean sectionExistsForCourse(UUID institutionId, UUID courseId, UUID sectionId) {
        Boolean exists = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                      FROM sections s
                      JOIN departments d ON d.id = s.department_id
                      JOIN courses c ON c.department_id = d.id
                     WHERE s.id = :sectionId
                       AND c.id = :courseId
                       AND d.institution_id = :institutionId
                       AND s.deleted_at IS NULL
                       AND c.deleted_at IS NULL
                       AND d.deleted_at IS NULL)
                """,
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("courseId", courseId)
                        .addValue("sectionId", sectionId),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    private static UserProfile mapProfile(ResultSet rs, int rowNum) throws SQLException {
        return new UserProfile(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("phone"),
                UserStatus.valueOf(rs.getString("status")),
                rs.getBoolean("mfa_enabled"),
                instant(rs, "last_login_at"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private static UserRoleGrantDetail mapGrant(ResultSet rs, int rowNum) throws SQLException {
        return new UserRoleGrantDetail(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("role_code"),
                ScopeType.valueOf(rs.getString("scope_type")),
                rs.getObject("department_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                instant(rs, "assigned_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
