package com.cie.attainment.auth.login;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC implementation of {@link LoginAttemptRepository}. */
@Repository
public class JdbcLoginAttemptRepository implements LoginAttemptRepository {

    private static final String INSERT_ATTEMPT = """
            INSERT INTO login_attempts (
                institution_id, user_id, email, successful, failure_reason,
                ip_address, user_agent, attempted_at)
            VALUES (
                :institutionId, :userId, :email, :successful, :failureReason,
                CAST(:ipAddress AS inet), :userAgent, :attemptedAt)
            """;

    private static final String FAILURES_FOR_USER = """
            SELECT count(*)         AS failures,
                   max(attempted_at) AS last_failure
              FROM login_attempts
             WHERE user_id = :userId
               AND NOT successful
               AND attempted_at >= :since
            """;

    private static final String FAILURES_FOR_IP = """
            SELECT count(*)
              FROM login_attempts
             WHERE ip_address = CAST(:ipAddress AS inet)
               AND NOT successful
               AND attempted_at >= :since
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcLoginAttemptRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(LoginAttempt attempt) {
        jdbc.update(INSERT_ATTEMPT, new MapSqlParameterSource()
                .addValue("institutionId", attempt.institutionId())
                .addValue("userId", attempt.userId())
                .addValue("email", attempt.email())
                .addValue("successful", attempt.successful())
                .addValue("failureReason", attempt.failureReason())
                .addValue("ipAddress", attempt.ipAddress())
                .addValue("userAgent", attempt.userAgent())
                .addValue("attemptedAt", attempt.attemptedAt()));
    }

    @Override
    public LoginFailureWindow failuresForUser(UUID userId, Instant since) {
        return jdbc.queryForObject(
                FAILURES_FOR_USER,
                Map.of("userId", userId, "since", since),
                (resultSet, rowNumber) -> {
                    OffsetDateTime last = resultSet.getObject("last_failure", OffsetDateTime.class);
                    return new LoginFailureWindow(
                            resultSet.getLong("failures"),
                            last == null ? null : last.toInstant());
                });
    }

    @Override
    public long failuresForIp(String ipAddress, Instant since) {
        Long failures = jdbc.queryForObject(
                FAILURES_FOR_IP,
                Map.of("ipAddress", ipAddress, "since", since),
                Long.class);
        return failures == null ? 0L : failures;
    }
}
