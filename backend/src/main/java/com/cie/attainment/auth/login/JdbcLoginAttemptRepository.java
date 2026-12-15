package com.cie.attainment.auth.login;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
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

    private static final String CLEAR_FAILURES_FOR_USER =
            "DELETE FROM login_attempts WHERE user_id = :userId AND NOT successful";

    private static final String PURGE_OLDER_THAN =
            "DELETE FROM login_attempts WHERE attempted_at < :before";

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
                .addValue("attemptedAt", Timestamp.from(attempt.attemptedAt())));
    }

    @Override
    public LoginFailureWindow failuresForUser(UUID userId, Instant since) {
        return jdbc.queryForObject(
                FAILURES_FOR_USER,
                new MapSqlParameterSource("userId", userId)
                        .addValue("since", Timestamp.from(since)),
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
                new MapSqlParameterSource("ipAddress", ipAddress)
                        .addValue("since", Timestamp.from(since)),
                Long.class);
        return failures == null ? 0L : failures;
    }

    @Override
    public void clearFailuresForUser(UUID userId) {
        jdbc.update(CLEAR_FAILURES_FOR_USER, new MapSqlParameterSource("userId", userId));
    }

    @Override
    public int purgeOlderThan(Instant before) {
        return jdbc.update(PURGE_OLDER_THAN,
                new MapSqlParameterSource("before", Timestamp.from(before)));
    }
}
