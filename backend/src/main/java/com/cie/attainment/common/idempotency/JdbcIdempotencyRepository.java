package com.cie.attainment.common.idempotency;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL implementation of {@link IdempotencyRepository}.
 *
 * <p>Expiry uses the database clock ({@code now()}) so multiple application instances agree on when
 * a key is reusable, even if their clocks drift.</p>
 */
@Repository
public class JdbcIdempotencyRepository implements IdempotencyRepository {

    private static final String SCOPE_PREDICATE = """
            actor_id = :actorId
              AND http_method = :method
              AND request_path = :path
              AND idempotency_key = :key
            """;

    private static final String TRY_START = """
            INSERT INTO idempotency_keys (
                institution_id, actor_id, http_method, request_path, idempotency_key,
                request_hash, status, expires_at)
            VALUES (
                :institutionId, :actorId, :method, :path, :key,
                :fingerprint, 'IN_PROGRESS', now() + make_interval(secs => :ttlSeconds))
            ON CONFLICT (actor_id, http_method, request_path, idempotency_key) DO NOTHING
            """;

    private static final String RESTART = """
            UPDATE idempotency_keys
               SET status = 'IN_PROGRESS',
                   request_hash = :fingerprint,
                   response_status = NULL,
                   response_body = NULL,
                   expires_at = now() + make_interval(secs => :ttlSeconds)
             WHERE %s
               AND (expires_at <= now() OR status = 'FAILED')
            """.formatted(SCOPE_PREDICATE);

    private static final String FIND = """
            SELECT request_hash,
                   status,
                   response_status,
                   response_body::text AS response_body,
                   (expires_at <= now()) AS expired
              FROM idempotency_keys
             WHERE %s
            """.formatted(SCOPE_PREDICATE);

    private static final String COMPLETE = """
            UPDATE idempotency_keys
               SET status = 'COMPLETED',
                   response_status = :responseStatus,
                   response_body = CAST(:responseBody AS jsonb)
             WHERE %s
               AND status = 'IN_PROGRESS'
            """.formatted(SCOPE_PREDICATE);

    private static final String FAIL = """
            UPDATE idempotency_keys
               SET status = 'FAILED'
             WHERE %s
            """.formatted(SCOPE_PREDICATE);

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcIdempotencyRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean tryStart(IdempotencyScope scope, String fingerprint, Duration ttl) {
        MapSqlParameterSource parameters = parameters(scope)
                .addValue("fingerprint", fingerprint)
                .addValue("ttlSeconds", ttl.toSeconds());
        return jdbc.update(TRY_START, parameters) == 1;
    }

    @Override
    public boolean restart(IdempotencyScope scope, String fingerprint, Duration ttl) {
        MapSqlParameterSource parameters = parameters(scope)
                .addValue("fingerprint", fingerprint)
                .addValue("ttlSeconds", ttl.toSeconds());
        return jdbc.update(RESTART, parameters) == 1;
    }

    @Override
    public Optional<StoredIdempotentResponse> find(IdempotencyScope scope) {
        List<StoredIdempotentResponse> rows = jdbc.query(
                FIND,
                parameters(scope),
                (resultSet, rowNumber) -> new StoredIdempotentResponse(
                        resultSet.getString("request_hash"),
                        IdempotencyStatus.valueOf(resultSet.getString("status")),
                        resultSet.getBoolean("expired"),
                        (Integer) resultSet.getObject("response_status"),
                        resultSet.getString("response_body")));
        return rows.stream().findFirst();
    }

    @Override
    public void complete(IdempotencyScope scope, int responseStatus, String responseBody) {
        MapSqlParameterSource parameters = parameters(scope)
                .addValue("responseStatus", responseStatus)
                .addValue("responseBody", responseBody);
        jdbc.update(COMPLETE, parameters);
    }

    @Override
    public void fail(IdempotencyScope scope) {
        jdbc.update(FAIL, parameters(scope));
    }

    @Override
    public int purgeExpired(Instant before) {
        return jdbc.update(
                "DELETE FROM idempotency_keys WHERE expires_at <= :before",
                new MapSqlParameterSource("before", Timestamp.from(before)));
    }

    private static MapSqlParameterSource parameters(IdempotencyScope scope) {
        return new MapSqlParameterSource()
                .addValue("institutionId", scope.institutionId())
                .addValue("actorId", scope.actorId())
                .addValue("method", scope.method())
                .addValue("path", scope.path())
                .addValue("key", scope.key());
    }
}
