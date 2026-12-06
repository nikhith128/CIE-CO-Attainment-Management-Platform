package com.cie.attainment.auth.identity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC implementation of {@link UserAccountRepository}. */
@Repository
public class JdbcUserAccountRepository implements UserAccountRepository {

    private static final String SELECT_COLUMNS = """
            SELECT id, institution_id, department_id, full_name, email, password_hash,
                   status, mfa_enabled, last_login_at, deleted_at
              FROM users
            """;

    private static final String FIND_BY_EMAIL =
            SELECT_COLUMNS + " WHERE email = :email AND deleted_at IS NULL";
    private static final String FIND_BY_ID =
            SELECT_COLUMNS + " WHERE id = :id AND deleted_at IS NULL";
    private static final String TOUCH_LAST_LOGIN =
            "UPDATE users SET last_login_at = :at WHERE id = :id";

    private static final RowMapper<UserAccount> ROW_MAPPER =
            JdbcUserAccountRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcUserAccountRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UserAccount> findByEmail(String normalizedEmail) {
        List<UserAccount> rows = jdbc.query(
                FIND_BY_EMAIL, Map.of("email", normalizedEmail), ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        List<UserAccount> rows = jdbc.query(FIND_BY_ID, Map.of("id", id), ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public void touchLastLogin(UUID id, Instant at) {
        jdbc.update(TOUCH_LAST_LOGIN, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("at", Timestamp.from(at)));
    }

    private static UserAccount mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new UserAccount(
                resultSet.getObject("id", UUID.class),
                resultSet.getObject("institution_id", UUID.class),
                resultSet.getObject("department_id", UUID.class),
                resultSet.getString("full_name"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                UserStatus.valueOf(resultSet.getString("status")),
                resultSet.getBoolean("mfa_enabled"),
                instant(resultSet, "last_login_at"),
                instant(resultSet, "deleted_at"));
    }

    private static Instant instant(ResultSet resultSet, String column) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
