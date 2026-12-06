package com.cie.attainment.auth.identity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC implementation of {@link UserRoleGrantRepository}. */
@Repository
public class JdbcUserRoleGrantRepository implements UserRoleGrantRepository {

    private static final String FIND_ACTIVE_GRANTS = """
            SELECT r.name AS role_code,
                   ur.scope_type,
                   ur.department_id,
                   ur.course_id,
                   ur.section_id
              FROM user_role ur
              JOIN roles r ON r.id = ur.role_id
             WHERE ur.user_id = :userId
               AND ur.revoked_at IS NULL
               AND ur.deleted_at IS NULL
               AND r.deleted_at IS NULL
            UNION
            SELECT 'COURSE_FACULTY' AS role_code,
                   CASE WHEN cf.section_id IS NULL THEN 'COURSE' ELSE 'SECTION' END AS scope_type,
                   NULL::uuid AS department_id,
                   cf.course_id,
                   cf.section_id
              FROM course_faculty cf
              JOIN courses c ON c.id = cf.course_id
              JOIN users u ON u.id = cf.faculty_user_id
             WHERE cf.faculty_user_id = :userId
               AND cf.deleted_at IS NULL
               AND c.deleted_at IS NULL
               AND u.deleted_at IS NULL
               AND u.status = 'ACTIVE'
             ORDER BY 1, 2, 3, 4, 5
            """;

    private static final RowMapper<UserRoleGrant> ROW_MAPPER =
            JdbcUserRoleGrantRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcUserRoleGrantRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<UserRoleGrant> findActiveGrants(UUID userId) {
        return jdbc.query(FIND_ACTIVE_GRANTS, Map.of("userId", userId), ROW_MAPPER);
    }

    private static UserRoleGrant mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new UserRoleGrant(
                resultSet.getString("role_code"),
                ScopeType.valueOf(resultSet.getString("scope_type")),
                resultSet.getObject("department_id", UUID.class),
                resultSet.getObject("course_id", UUID.class),
                resultSet.getObject("section_id", UUID.class));
    }
}
