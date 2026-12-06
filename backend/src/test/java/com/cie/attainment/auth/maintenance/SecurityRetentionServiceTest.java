package com.cie.attainment.auth.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.common.idempotency.IdempotencyRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SecurityRetentionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T03:15:00Z");

    @Mock
    private RevokedTokenRepository revokedTokens;

    @Mock
    private IdempotencyRepository idempotencyKeys;

    @Mock
    private LoginAttemptRepository loginAttempts;

    @Test
    void purgeExpiredDeletesTokensIdempotencyAndAgedAttempts() {
        RetentionProperties properties =
                new RetentionProperties(true, "0 15 3 * * *", Duration.ofDays(30));
        SecurityRetentionService service = new SecurityRetentionService(
                revokedTokens,
                idempotencyKeys,
                loginAttempts,
                properties,
                Clock.fixed(NOW, ZoneOffset.UTC));

        Instant expectedAttemptCutoff = NOW.minus(Duration.ofDays(30));
        when(revokedTokens.purgeExpired(NOW)).thenReturn(3);
        when(idempotencyKeys.purgeExpired(NOW)).thenReturn(5);
        when(loginAttempts.purgeOlderThan(expectedAttemptCutoff)).thenReturn(12);

        SecurityRetentionService.PurgeSummary summary = service.purgeExpired();

        assertThat(summary.revokedTokens()).isEqualTo(3);
        assertThat(summary.idempotencyKeys()).isEqualTo(5);
        assertThat(summary.loginAttempts()).isEqualTo(12);
        verify(revokedTokens).purgeExpired(NOW);
        verify(idempotencyKeys).purgeExpired(NOW);
        verify(loginAttempts).purgeOlderThan(expectedAttemptCutoff);
    }

    @Test
    void rejectsNegativeLoginAttemptRetention() {
        assertThatThrownBy(() -> new RetentionProperties(
                true, "0 15 3 * * *", Duration.ofMinutes(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
