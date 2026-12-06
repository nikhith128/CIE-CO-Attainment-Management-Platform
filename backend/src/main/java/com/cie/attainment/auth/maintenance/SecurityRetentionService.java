package com.cie.attainment.auth.maintenance;

import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.common.idempotency.IdempotencyRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cleans up expired rows from {@code auth_token_revocations}, {@code idempotency_keys} and aged
 * rows from {@code login_attempts}.
 *
 * <p>Scheduled execution is enabled only when {@code app.retention.enabled=true} (disabled in the
 * database-less {@code test} profile). No business or audit tables are touched.</p>
 */
@Service
public class SecurityRetentionService {

    private static final Logger log = LoggerFactory.getLogger(SecurityRetentionService.class);

    public record PurgeSummary(int revokedTokens, int idempotencyKeys, int loginAttempts) {
    }

    private final RevokedTokenRepository revokedTokens;
    private final IdempotencyRepository idempotencyKeys;
    private final LoginAttemptRepository loginAttempts;
    private final RetentionProperties properties;
    private final Clock clock;

    public SecurityRetentionService(
            RevokedTokenRepository revokedTokens,
            IdempotencyRepository idempotencyKeys,
            LoginAttemptRepository loginAttempts,
            RetentionProperties properties,
            Clock clock) {
        this.revokedTokens = revokedTokens;
        this.idempotencyKeys = idempotencyKeys;
        this.loginAttempts = loginAttempts;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.retention.cron:0 15 3 * * *}", zone = "UTC")
    @Transactional
    public PurgeSummary purgeExpired() {
        Instant now = clock.instant();
        Instant attemptCutoff = now.minus(properties.loginAttemptMaxAge());

        int purgedTokens = revokedTokens.purgeExpired(now);
        int purgedIdempotency = idempotencyKeys.purgeExpired(now);
        int purgedAttempts = loginAttempts.purgeOlderThan(attemptCutoff);

        if (purgedTokens > 0 || purgedIdempotency > 0 || purgedAttempts > 0) {
            log.info(
                    "Purged expired security records: revocations={}, idempotencyKeys={}, loginAttempts={}",
                    purgedTokens,
                    purgedIdempotency,
                    purgedAttempts);
        }
        return new PurgeSummary(purgedTokens, purgedIdempotency, purgedAttempts);
    }
}
