package com.cie.attainment.auth.password;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC implementation of {@link PasswordResetTokenRepository}. */
@Repository
public class JdbcPasswordResetTokenRepository implements PasswordResetTokenRepository {

    private static final RowMapper<PasswordResetToken> ROW_MAPPER =
            JdbcPasswordResetTokenRepository::mapRow;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcPasswordResetTokenRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(
            UUID id,
            UUID institutionId,
            UUID userId,
            String tokenHash,
            Instant expiresAt,
            String requestedIp,
            UUID actorId) {
        jdbc.update(
                """
                INSERT INTO password_reset_tokens (
                    id, institution_id, user_id, token_hash, expires_at, requested_ip, updated_by)
                VALUES (
                    :id, :institutionId, :userId, :tokenHash, :expiresAt,
                    CAST(:requestedIp AS inet), :updatedBy)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("institutionId", institutionId)
                        .addValue("userId", userId)
                        .addValue("tokenHash", tokenHash)
                        .addValue("expiresAt", Timestamp.from(expiresAt))
                        .addValue("requestedIp", requestedIp)
                        .addValue("updatedBy", actorId));
    }

    @Override
    public Optional<PasswordResetToken> findByTokenHash(String tokenHash) {
        List<PasswordResetToken> rows = jdbc.query(
                """
                SELECT id, institution_id, user_id, token_hash, expires_at, used_at
                  FROM password_reset_tokens
                 WHERE token_hash = :tokenHash
                """,
                new MapSqlParameterSource("tokenHash", tokenHash),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean markUsed(UUID id, Instant usedAt, UUID actorId) {
        int updated = jdbc.update(
                """
                UPDATE password_reset_tokens
                   SET used_at = :usedAt,
                       updated_by = :updatedBy
                 WHERE id = :id
                   AND used_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("usedAt", Timestamp.from(usedAt))
                        .addValue("updatedBy", actorId));
        return updated == 1;
    }

    @Override
    public void invalidateActiveForUser(UUID userId, Instant now, UUID actorId) {
        jdbc.update(
                """
                UPDATE password_reset_tokens
                   SET used_at = :now,
                       updated_by = :updatedBy
                 WHERE user_id = :userId
                   AND used_at IS NULL
                   AND expires_at > :now
                """,
                new MapSqlParameterSource()
                        .addValue("userId", userId)
                        .addValue("now", Timestamp.from(now))
                        .addValue("updatedBy", actorId));
    }

    private static PasswordResetToken mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new PasswordResetToken(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("token_hash"),
                instant(rs, "expires_at"),
                instant(rs, "used_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
