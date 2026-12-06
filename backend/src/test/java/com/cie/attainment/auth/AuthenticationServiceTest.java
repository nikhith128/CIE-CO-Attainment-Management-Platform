package com.cie.attainment.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.config.AuthProperties;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptService;
import com.cie.attainment.auth.token.IssuedToken;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditContext;
import com.cie.attainment.audit.AuditContextFactory;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.RateLimitException;
import com.cie.attainment.common.error.UnauthorizedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final String EMAIL = "faculty@example.edu";
    private static final String PASSWORD = "correct-horse-battery";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID TOKEN_ID = UUID.randomUUID();
    private static final AuditContext CONTEXT =
            new AuditContext(null, null, "10.0.0.7", "JUnit", "corr-1");

    @Mock
    private UserAccountRepository users;
    @Mock
    private UserRoleGrantRepository userRoles;
    @Mock
    private RevokedTokenRepository revocations;
    @Mock
    private LoginAttemptService loginAttempts;
    @Mock
    private TokenService tokenService;
    @Mock
    private AuditService auditService;
    @Mock
    private AuditContextFactory auditContextFactory;
    @Mock
    private AuthProperties authProperties;
    @Mock
    private Clock clock;

    private PasswordEncoder passwordEncoder;
    private AuthenticationService service;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        service = new AuthenticationService(
                users,
                userRoles,
                revocations,
                loginAttempts,
                tokenService,
                passwordEncoder,
                auditService,
                auditContextFactory,
                authProperties,
                clock);

        when(clock.instant()).thenReturn(NOW);
        // Logout never resolves the caller context, so this stub is only used by login tests.
        lenient().when(auditContextFactory.current()).thenReturn(CONTEXT);
    }

    @Test
    void unknownEmailGetsAGenericErrorAndIsRecorded() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_INVALID_CREDENTIALS));

        verify(loginAttempts).recordFailure(
                isNull(), isNull(), eq(EMAIL), eq(AuthenticationService.UNKNOWN_EMAIL),
                eq(CONTEXT), eq(NOW));
        verifyNoInteractions(tokenService);
        verifyNoInteractions(auditService);
    }

    @Test
    void wrongPasswordGetsAGenericErrorAndIsRecorded() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser()));
        when(loginAttempts.accountIsLocked(USER_ID, NOW)).thenReturn(false);

        assertThatThrownBy(() -> service.login(EMAIL, "wrong-password"))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_INVALID_CREDENTIALS));

        verify(loginAttempts).recordFailure(
                eq(USER_ID), eq(INSTITUTION_ID), eq(EMAIL), eq(AuthenticationService.BAD_PASSWORD),
                eq(CONTEXT), eq(NOW));
        verify(users, never()).touchLastLogin(any(), any());
        verifyNoInteractions(tokenService);
    }

    @Test
    void inactiveUserCannotAuthenticate() {
        UserAccount inactive = user(UserStatus.INACTIVE, passwordEncoder.encode(PASSWORD));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_INVALID_CREDENTIALS));

        verify(loginAttempts).recordFailure(
                eq(USER_ID), eq(INSTITUTION_ID), eq(EMAIL), eq(AuthenticationService.ACCOUNT_INACTIVE),
                eq(CONTEXT), eq(NOW));
        verifyNoInteractions(tokenService);
    }

    @Test
    void lockedStatusIsReported() {
        UserAccount locked = user(UserStatus.LOCKED, passwordEncoder.encode(PASSWORD));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(locked));

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_ACCOUNT_LOCKED));

        verify(loginAttempts).recordFailure(
                eq(USER_ID), eq(INSTITUTION_ID), eq(EMAIL), eq(AuthenticationService.ACCOUNT_STATUS_LOCKED),
                eq(CONTEXT), eq(NOW));
        verifyNoInteractions(tokenService);
    }

    @Test
    void derivedLockoutIsReported() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser()));
        when(loginAttempts.accountIsLocked(USER_ID, NOW)).thenReturn(true);

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_ACCOUNT_LOCKED));

        verify(loginAttempts).recordFailure(
                eq(USER_ID), eq(INSTITUTION_ID), eq(EMAIL), eq(AuthenticationService.LOCKOUT_ACTIVE),
                eq(CONTEXT), eq(NOW));
        verifyNoInteractions(tokenService);
    }

    @Test
    void throttledIpIsRejectedBeforeTheUserIsLookedUp() {
        when(loginAttempts.ipIsThrottled("10.0.0.7", NOW)).thenReturn(true);
        when(authProperties.lockout())
                .thenReturn(new AuthProperties.Lockout(5, Duration.ofMinutes(15), Duration.ofMinutes(15)));

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOfSatisfying(RateLimitException.class,
                        exception -> {
                            assertThat(exception.errorCode()).isEqualTo(ErrorCode.RATE_LIMITED);
                            assertThat(exception.status().value()).isEqualTo(429);
                            assertThat(exception.retryAfterSeconds()).isEqualTo(900L);
                        });

        verifyNoInteractions(users);
        verify(loginAttempts, never()).recordFailure(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ssoUserWithoutAPasswordCannotUseCredentialLogin() {
        UserAccount sso = user(UserStatus.ACTIVE, null);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(sso));
        when(loginAttempts.accountIsLocked(USER_ID, NOW)).thenReturn(false);

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOf(UnauthorizedException.class);

        verifyNoInteractions(tokenService);
    }

    @Test
    void successfulLoginReturnsTheTokenAndAuditsIt() {
        UserAccount user = activeUser();
        UserRoleGrant grant = new UserRoleGrant(
                "COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null);
        IssuedToken issued = new IssuedToken("signed-token", TOKEN_ID, NOW.plus(Duration.ofMinutes(60)));
        AuditContext actorContext = new AuditContext(
                INSTITUTION_ID, USER_ID, "10.0.0.7", "JUnit", "corr-1");

        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(loginAttempts.accountIsLocked(USER_ID, NOW)).thenReturn(false);
        when(authProperties.mfaRequired()).thenReturn(false);
        when(tokenService.issue(USER_ID, INSTITUTION_ID)).thenReturn(issued);
        when(userRoles.findActiveGrants(USER_ID)).thenReturn(List.of(grant));
        when(auditContextFactory.forActor(INSTITUTION_ID, USER_ID)).thenReturn(actorContext);

        LoginResult result = service.login(EMAIL, PASSWORD);

        assertThat(result.user()).isEqualTo(user);
        assertThat(result.grants()).containsExactly(grant);
        assertThat(result.token()).isEqualTo(issued);
        verify(users).touchLastLogin(USER_ID, NOW);
        verify(loginAttempts).recordSuccess(user, CONTEXT, NOW);
        verify(auditService).record(
                eq(actorContext), eq(AuditAction.LOGIN), eq("users"), eq(USER_ID),
                isNull(), isNull(), isNull());
    }

    @Test
    void mfaHookWithholdsTheToken() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser()));
        when(loginAttempts.accountIsLocked(USER_ID, NOW)).thenReturn(false);
        when(authProperties.mfaRequired()).thenReturn(true);

        assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_MFA_REQUIRED));

        verify(users, never()).touchLastLogin(any(), any());
        verifyNoInteractions(tokenService);
    }

    @Test
    void logoutRevokesThePresentedTokenAndAudits() {
        Instant expiresAt = NOW.plus(Duration.ofMinutes(30));
        JwtPrincipal principal = new JwtPrincipal(
                USER_ID, INSTITUTION_ID, TOKEN_ID, expiresAt, List.of(), Set.of());

        service.logout(principal);

        verify(revocations).revoke(TOKEN_ID, USER_ID, NOW, expiresAt, "LOGOUT");
        verify(auditService).recordAction(AuditAction.LOGOUT, "users", USER_ID, null);
    }

    @Test
    void logoutDoesNotRevokeAnAlreadyExpiredTokenButStillAudits() {
        JwtPrincipal principal = new JwtPrincipal(
                USER_ID, INSTITUTION_ID, TOKEN_ID, NOW.minusSeconds(1), List.of(), Set.of());

        service.logout(principal);

        verify(revocations, never()).revoke(any(), any(), any(), any(), any());
        verify(auditService).recordAction(AuditAction.LOGOUT, "users", USER_ID, null);
    }

    private UserAccount activeUser() {
        return user(UserStatus.ACTIVE, passwordEncoder.encode(PASSWORD));
    }

    private static UserAccount user(UserStatus status, String passwordHash) {
        return new UserAccount(
                USER_ID, INSTITUTION_ID, null, "A. Faculty", EMAIL,
                passwordHash, status, false, null, null);
    }
}
