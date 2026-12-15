package com.cie.attainment.auth.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditContext;
import com.cie.attainment.audit.AuditContextFactory;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.common.error.UnauthorizedException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @Mock
    private UserAccountRepository accounts;

    @Mock
    private UserManagementRepository userManagement;

    @Mock
    private PasswordResetTokenRepository resetTokens;

    @Mock
    private LoginAttemptRepository loginAttempts;

    @Mock
    private PasswordResetNotifier notifier;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    @Mock
    private AuditContextFactory auditContextFactory;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private PasswordService service;

    @BeforeEach
    void setUp() {
        service = new PasswordService(
                accounts,
                userManagement,
                resetTokens,
                loginAttempts,
                passwordEncoder,
                notifier,
                authorization,
                audit,
                auditContextFactory,
                Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMinutes(30));
    }

    @Test
    void changePasswordVerifiesCurrentUpdatesHashAndAudits() {
        UserAccount user = new UserAccount(
                USER_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                passwordEncoder.encode("old-password-123"), UserStatus.ACTIVE, false, null, null);
        when(accounts.findById(USER_ID)).thenReturn(Optional.of(user));

        service.changePassword(USER_ID, "old-password-123", "new-password-123");

        verify(userManagement).updatePasswordHash(
                eq(INSTITUTION_ID),
                eq(USER_ID),
                argThat(hash -> passwordEncoder.matches("new-password-123", hash)),
                eq(USER_ID));
        verify(audit).recordUpdate(
                eq("users"),
                eq(USER_ID),
                argThat(m -> !m.containsKey("password")),
                argThat(m -> !m.containsKey("password")),
                eq("PASSWORD_CHANGED"));
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        UserAccount user = new UserAccount(
                USER_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                passwordEncoder.encode("old-password-123"), UserStatus.ACTIVE, false, null, null);
        when(accounts.findById(USER_ID)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.changePassword(USER_ID, "wrong-password", "new-password-123"))
                .isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(userManagement);
    }

    @Test
    void requestResetSilentlyIgnoresUnknownEmail() {
        when(accounts.findByEmail("nobody@example.edu")).thenReturn(Optional.empty());

        service.requestReset("nobody@example.edu");

        verifyNoInteractions(resetTokens, notifier, audit);
    }

    @Test
    void requestResetIssuesHashedTokenAndNotifies() {
        UserAccount user = new UserAccount(
                USER_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                "hash", UserStatus.ACTIVE, false, null, null);
        when(accounts.findByEmail("faculty@example.edu")).thenReturn(Optional.of(user));
        when(auditContextFactory.current()).thenReturn(
                new AuditContext(null, null, "10.0.0.1", "JUnit", "corr-1"));
        when(auditContextFactory.forActor(INSTITUTION_ID, USER_ID)).thenReturn(
                new AuditContext(INSTITUTION_ID, USER_ID, "10.0.0.1", "JUnit", "corr-1"));

        service.requestReset(" Faculty@Example.EDU ");

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(notifier).notifyResetRequested(eq(user), rawTokenCaptor.capture(), eq(NOW.plus(Duration.ofMinutes(30))));
        String rawToken = rawTokenCaptor.getValue();
        assertThat(rawToken).isNotBlank();

        verify(resetTokens).invalidateActiveForUser(USER_ID, NOW, USER_ID);
        verify(resetTokens).insert(
                any(),
                eq(INSTITUTION_ID),
                eq(USER_ID),
                eq(PasswordService.sha256Hex(rawToken)),
                eq(NOW.plus(Duration.ofMinutes(30))),
                eq("10.0.0.1"),
                eq(USER_ID));
    }

    @Test
    void confirmResetValidatesTokenUpdatesPasswordAndClearsFailures() {
        String rawToken = "sample-reset-token-12345";
        String hash = PasswordService.sha256Hex(rawToken);
        PasswordResetToken storedToken = new PasswordResetToken(
                UUID.randomUUID(), INSTITUTION_ID, USER_ID, hash, NOW.plusSeconds(300), null);
        UserAccount user = new UserAccount(
                USER_ID, INSTITUTION_ID, null, "Faculty", "faculty@example.edu",
                "old", UserStatus.ACTIVE, false, null, null);

        when(resetTokens.findByTokenHash(hash)).thenReturn(Optional.of(storedToken));
        when(accounts.findById(USER_ID)).thenReturn(Optional.of(user));
        when(resetTokens.markUsed(storedToken.id(), NOW, USER_ID)).thenReturn(true);
        when(auditContextFactory.forActor(INSTITUTION_ID, USER_ID)).thenReturn(
                new AuditContext(INSTITUTION_ID, USER_ID, "10.0.0.1", "JUnit", "corr-1"));

        service.confirmReset(rawToken, "brand-new-password-123");

        verify(userManagement).updatePasswordHash(
                eq(INSTITUTION_ID),
                eq(USER_ID),
                argThat(encoded -> passwordEncoder.matches("brand-new-password-123", encoded)),
                eq(USER_ID));
        verify(loginAttempts).clearFailuresForUser(USER_ID);
        verify(audit).record(
                any(),
                eq(AuditAction.UPDATE),
                eq("users"),
                eq(USER_ID),
                any(),
                any(),
                eq("PASSWORD_RESET_COMPLETED"));
    }

    @Test
    void confirmResetRejectsExpiredToken() {
        String rawToken = "expired-token";
        String hash = PasswordService.sha256Hex(rawToken);
        PasswordResetToken expired = new PasswordResetToken(
                UUID.randomUUID(), INSTITUTION_ID, USER_ID, hash, NOW.minusSeconds(1), null);
        when(resetTokens.findByTokenHash(hash)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.confirmReset(rawToken, "brand-new-password-123"))
                .isInstanceOf(ValidationException.class);
        verifyNoInteractions(userManagement);
    }
}
