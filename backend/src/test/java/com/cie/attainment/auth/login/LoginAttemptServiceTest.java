package com.cie.attainment.auth.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.config.AuthProperties;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.audit.AuditContext;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    @Mock
    private LoginAttemptRepository repository;

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService(
                repository,
                new AuthProperties(false, new AuthProperties.Lockout(
                        5, Duration.ofMinutes(15), Duration.ofMinutes(15))));
    }

    @Test
    void accountIsNotLockedBelowTheThreshold() {
        when(repository.failuresForUser(any(), any()))
                .thenReturn(new LoginAttemptRepository.LoginFailureWindow(4, NOW.minusSeconds(30)));

        assertThat(service.accountIsLocked(UUID.randomUUID(), NOW)).isFalse();
    }

    @Test
    void accountIsLockedAtTheThresholdInsideTheLockDuration() {
        when(repository.failuresForUser(any(), any()))
                .thenReturn(new LoginAttemptRepository.LoginFailureWindow(5, NOW.minusSeconds(60)));

        assertThat(service.accountIsLocked(UUID.randomUUID(), NOW)).isTrue();
    }

    @Test
    void accountUnlocksWhenTheLockDurationHasPassed() {
        when(repository.failuresForUser(any(), any()))
                .thenReturn(new LoginAttemptRepository.LoginFailureWindow(5, NOW.minus(Duration.ofMinutes(20))));

        assertThat(service.accountIsLocked(UUID.randomUUID(), NOW)).isFalse();
    }

    @Test
    void accountWithoutFailuresIsNotLocked() {
        when(repository.failuresForUser(any(), any()))
                .thenReturn(new LoginAttemptRepository.LoginFailureWindow(0, null));

        assertThat(service.accountIsLocked(UUID.randomUUID(), NOW)).isFalse();
    }

    @Test
    void ipThrottlingIgnoresANullAddress() {
        assertThat(service.ipIsThrottled(null, NOW)).isFalse();
    }

    @Test
    void ipIsThrottledAtTheThreshold() {
        when(repository.failuresForIp(eq("10.0.0.7"), any())).thenReturn(5L);

        assertThat(service.ipIsThrottled("10.0.0.7", NOW)).isTrue();
    }

    @Test
    void ipIsNotThrottledBelowTheThreshold() {
        when(repository.failuresForIp(eq("10.0.0.7"), any())).thenReturn(4L);

        assertThat(service.ipIsThrottled("10.0.0.7", NOW)).isFalse();
    }

    @Test
    void recordsASuccessfulAttempt() {
        UserAccount user = user();
        AuditContext context = new AuditContext(null, null, "10.0.0.7", "JUnit", "corr-1");

        service.recordSuccess(user, context, NOW);

        ArgumentCaptor<LoginAttempt> captor = ArgumentCaptor.forClass(LoginAttempt.class);
        verify(repository).record(captor.capture());
        LoginAttempt attempt = captor.getValue();
        assertThat(attempt.successful()).isTrue();
        assertThat(attempt.failureReason()).isNull();
        assertThat(attempt.userId()).isEqualTo(user.id());
        assertThat(attempt.email()).isEqualTo(user.email());
        assertThat(attempt.ipAddress()).isEqualTo("10.0.0.7");
        assertThat(attempt.attemptedAt()).isEqualTo(NOW);
    }

    @Test
    void recordsAFailedAttemptWithItsReason() {
        AuditContext context = new AuditContext(null, null, "10.0.0.7", "JUnit", "corr-1");

        service.recordFailure(null, null, "nobody@example.edu", "UNKNOWN_EMAIL", context, NOW);

        ArgumentCaptor<LoginAttempt> captor = ArgumentCaptor.forClass(LoginAttempt.class);
        verify(repository).record(captor.capture());
        LoginAttempt attempt = captor.getValue();
        assertThat(attempt.successful()).isFalse();
        assertThat(attempt.failureReason()).isEqualTo("UNKNOWN_EMAIL");
        assertThat(attempt.email()).isEqualTo("nobody@example.edu");
    }

    private static UserAccount user() {
        return new UserAccount(
                UUID.randomUUID(), UUID.randomUUID(), null, "A. Faculty",
                "faculty@example.edu", "hash", UserStatus.ACTIVE, false, null, null);
    }
}
