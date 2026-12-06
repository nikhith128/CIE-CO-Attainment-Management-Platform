package com.cie.attainment.auth.token;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC implementation of {@link RevokedTokenRepository}. */
@Repository
public class JdbcRevokedTokenRepository implements RevokedTokenRepository {

    private static final String EXISTS_BY_JTI =
            "SELECT EXISTS (SELECT 1 FROM auth_token_revocations WHERE jti = :jti)";
    private static final String INSERT_REVOCATION = """
            INSERT INTO auth_token_revocations (jti, user_id, revoked_at, expires_at, reason)
            VALUES (:jti, :userId, :revokedAt, :expiresAt, :reason)
            ON CONFLICT (jti) DO NOTHING
            """;
    private static final String PURGE_EXPIRED =
            "DELETE FROM auth_token_revocations WHERE expires_at <= :before";

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcRevokedTokenRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean existsByJti(UUID jti) {
        Boolean exists = jdbc.queryForObject(EXISTS_BY_JTI, Map.of("jti", jti), Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void revoke(UUID jti, UUID userId, Instant revokedAt, Instant expiresAt, String reason) {
        jdbc.update(INSERT_REVOCATION, new MapSqlParameterSource()
                .addValue("jti", jti)
                .addValue("userId", userId)
                .addValue("revokedAt", Timestamp.from(revokedAt))
                .addValue("expiresAt", Timestamp.from(expiresAt))
                .addValue("reason", reason));
    }

    @Override
    public int purgeExpired(Instant before) {
        return jdbc.update(PURGE_EXPIRED, new MapSqlParameterSource("before", Timestamp.from(before)));
    }
}
