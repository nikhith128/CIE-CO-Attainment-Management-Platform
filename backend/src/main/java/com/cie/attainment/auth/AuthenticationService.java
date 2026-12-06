package com.cie.attainment.auth;

import com.cie.attainment.auth.config.AuthProperties;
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
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Credential sign-in and sign-out.
 *
 * <p>Security properties that matter here:</p>
 * <ul>
 *   <li>Failures are generic: the client learns only that the identifier or password was wrong, not
 *       which one, and an unknown email still costs one BCrypt comparison so response time does not
 *       reveal whether an account exists.</li>
 *   <li>Only {@code ACTIVE} accounts may authenticate; {@code INACTIVE} and {@code LOCKED} are
 *       rejected and, for {@code LOCKED}, reported as {@code AUTH_ACCOUNT_LOCKED}.</li>
 *   <li>Logout revokes the token's {@code jti}; the token is otherwise stateless.</li>
 *   <li>Both sign-in and sign-out write an audit row in the same transaction as the change.</li>
 * </ul>
 */
@Service
public class AuthenticationService {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationService.class);

    private static final String INVALID_CREDENTIALS = "The email or password is incorrect.";
    private static final String ACCOUNT_LOCKED =
            "This account is temporarily locked after too many failed sign-in attempts.";
    private static final String TOO_MANY_ATTEMPTS =
            "Too many failed sign-in attempts. Try again later.";
    private static final String MFA_REQUIRED =
            "Multi-factor authentication is required to complete sign-in.";

    /** Failure reasons stored in {@code login_attempts.failure_reason}. */
    static final String UNKNOWN_EMAIL = "UNKNOWN_EMAIL";
    static final String BAD_PASSWORD = "BAD_PASSWORD";
    static final String ACCOUNT_INACTIVE = "ACCOUNT_INACTIVE";
    static final String ACCOUNT_STATUS_LOCKED = "ACCOUNT_STATUS_LOCKED";
    static final String LOCKOUT_ACTIVE = "LOCKOUT_ACTIVE";

    private final UserAccountRepository users;
    private final UserRoleGrantRepository userRoles;
    private final RevokedTokenRepository revocations;
    private final LoginAttemptService loginAttempts;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final AuditContextFactory auditContextFactory;
    private final AuthProperties authProperties;
    private final Clock clock;

    /**
     * Hash used for the constant-time comparison when the email is unknown. Generated once per
     * process; it protects no real credential.
     */
    private final String dummyHash;

    public AuthenticationService(
            UserAccountRepository users,
            UserRoleGrantRepository userRoles,
            RevokedTokenRepository revocations,
            LoginAttemptService loginAttempts,
            TokenService tokenService,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            AuditContextFactory auditContextFactory,
            AuthProperties authProperties,
            Clock clock) {
        this.users = users;
        this.userRoles = userRoles;
        this.revocations = revocations;
        this.loginAttempts = loginAttempts;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.auditContextFactory = auditContextFactory;
        this.authProperties = authProperties;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Normalizes the login identifier (ADR-001 A01): trimmed and lower-cased email. */
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public LoginResult login(String email, String rawPassword) {
        Instant now = clock.instant();
        String normalizedEmail = normalizeEmail(email);
        AuditContext context = auditContextFactory.current();

        if (loginAttempts.ipIsThrottled(context.ipAddress(), now)) {
            // Deliberately not recorded: a throttled caller must not extend its own lockout.
            throw new RateLimitException(
                    TOO_MANY_ATTEMPTS, authProperties.lockout().window().toSeconds());
        }

        Optional<UserAccount> found = users.findByEmail(normalizedEmail);
        if (found.isEmpty()) {
            passwordEncoder.matches(rawPassword, dummyHash);
            loginAttempts.recordFailure(
                    null, null, normalizedEmail, UNKNOWN_EMAIL, context, now);
            throw invalidCredentials();
        }

        UserAccount user = found.get();

        if (user.status() == UserStatus.LOCKED) {
            loginAttempts.recordFailure(
                    user.id(), user.institutionId(), normalizedEmail,
                    ACCOUNT_STATUS_LOCKED, context, now);
            throw new UnauthorizedException(ErrorCode.AUTH_ACCOUNT_LOCKED, ACCOUNT_LOCKED);
        }

        if (!user.isActive()) {
            passwordEncoder.matches(rawPassword, dummyHash);
            loginAttempts.recordFailure(
                    user.id(), user.institutionId(), normalizedEmail,
                    ACCOUNT_INACTIVE, context, now);
            throw invalidCredentials();
        }

        if (loginAttempts.accountIsLocked(user.id(), now)) {
            loginAttempts.recordFailure(
                    user.id(), user.institutionId(), normalizedEmail,
                    LOCKOUT_ACTIVE, context, now);
            throw new UnauthorizedException(ErrorCode.AUTH_ACCOUNT_LOCKED, ACCOUNT_LOCKED);
        }

        String storedHash = user.passwordHash() == null ? dummyHash : user.passwordHash();
        if (!passwordEncoder.matches(rawPassword, storedHash)) {
            loginAttempts.recordFailure(
                    user.id(), user.institutionId(), normalizedEmail,
                    BAD_PASSWORD, context, now);
            throw invalidCredentials();
        }

        // MFA hook: no second factor is implemented in phase 1. Enabling the flag means tokens are
        // never issued from a password alone, which is the safe interpretation while the challenge
        // endpoint is still pending.
        if (authProperties.mfaRequired()) {
            throw new UnauthorizedException(ErrorCode.AUTH_MFA_REQUIRED, MFA_REQUIRED);
        }

        users.touchLastLogin(user.id(), now);
        loginAttempts.recordSuccess(user, context, now);

        IssuedToken token = tokenService.issue(user.id(), user.institutionId());
        List<UserRoleGrant> grants = userRoles.findActiveGrants(user.id());

        auditService.record(
                auditContextFactory.forActor(user.institutionId(), user.id()),
                AuditAction.LOGIN,
                "users",
                user.id(),
                null,
                null,
                null);

        log.info("Sign-in succeeded for user {}", user.id());
        return new LoginResult(user, grants, token);
    }

    /**
     * Revokes the presented token and records the sign-out. Safe to repeat: an already-revoked or
     * nearly expired token is not an error.
     */
    @Transactional
    public void logout(JwtPrincipal principal) {
        Instant now = clock.instant();

        if (principal.expiresAt().isAfter(now)) {
            revocations.revoke(
                    principal.tokenId(),
                    principal.userId(),
                    now,
                    principal.expiresAt(),
                    "LOGOUT");
        }
        auditService.recordAction(AuditAction.LOGOUT, "users", principal.userId(), null);
        log.info("Sign-out recorded for user {}", principal.userId());
    }

    private static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException(ErrorCode.AUTH_INVALID_CREDENTIALS, INVALID_CREDENTIALS);
    }
}
