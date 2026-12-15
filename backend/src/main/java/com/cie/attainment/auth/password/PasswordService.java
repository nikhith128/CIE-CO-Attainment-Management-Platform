package com.cie.attainment.auth.password;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditContextFactory;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.AuthenticationService;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.UnauthorizedException;
import com.cie.attainment.common.error.ValidationException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service password change and token-based password reset (FR-AUTH-008, FR-USER-008).
 *
 * <p>Security invariants:</p>
 * <ul>
 *   <li>{@link #requestReset} never reveals whether an email address exists.</li>
 *   <li>Tokens are stored only as SHA-256 hashes and are single-use.</li>
 *   <li>Passwords and raw tokens are never logged or written to audit payloads.</li>
 * </ul>
 */
@Service
public class PasswordService {

    public static final int MINIMUM_PASSWORD_LENGTH = 12;
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserAccountRepository accounts;
    private final UserManagementRepository userManagement;
    private final PasswordResetTokenRepository resetTokens;
    private final LoginAttemptRepository loginAttempts;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetNotifier notifier;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final AuditContextFactory auditContextFactory;
    private final Clock clock;
    private final Duration resetTtl;

    @Autowired
    public PasswordService(
            UserAccountRepository accounts,
            UserManagementRepository userManagement,
            PasswordResetTokenRepository resetTokens,
            LoginAttemptRepository loginAttempts,
            PasswordEncoder passwordEncoder,
            PasswordResetNotifier notifier,
            AuthorizationService authorization,
            AuditService audit,
            AuditContextFactory auditContextFactory,
            Clock clock,
            @Value("${app.auth.password-reset-ttl:30m}") Duration resetTtl) {
        this.accounts = accounts;
        this.userManagement = userManagement;
        this.resetTokens = resetTokens;
        this.loginAttempts = loginAttempts;
        this.passwordEncoder = passwordEncoder;
        this.notifier = notifier;
        this.authorization = authorization;
        this.audit = audit;
        this.auditContextFactory = auditContextFactory;
        this.clock = clock;
        this.resetTtl = resetTtl == null || resetTtl.isZero() || resetTtl.isNegative()
                ? Duration.ofMinutes(30)
                : resetTtl;
    }

    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        if (userId == null) {
            throw new UnauthorizedException(
                    ErrorCode.AUTH_SESSION_EXPIRED, "Authentication is required.");
        }
        if (currentPassword == null || currentPassword.isBlank()) {
            throw new ValidationException("currentPassword", "currentPassword is required.");
        }
        validateNewPassword(newPassword);

        UserAccount user = accounts.findById(userId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new UnauthorizedException(
                        ErrorCode.AUTH_SESSION_EXPIRED, "The session is invalid or has expired."));

        if (user.passwordHash() == null || !passwordEncoder.matches(currentPassword, user.passwordHash())) {
            throw new UnauthorizedException(
                    ErrorCode.AUTH_INVALID_CREDENTIALS, "The current password is incorrect.");
        }
        if (passwordEncoder.matches(newPassword, user.passwordHash())) {
            throw new ValidationException(
                    "newPassword", "New password must differ from the current password.");
        }

        String newHash = passwordEncoder.encode(newPassword);
        userManagement.updatePasswordHash(user.institutionId(), user.id(), newHash, user.id());
        audit.recordUpdate(
                "users",
                user.id(),
                Map.of("passwordChanged", false),
                Map.of("passwordChanged", true),
                "PASSWORD_CHANGED");
    }

    /**
     * Public self-service password reset request. Always succeeds silently for unknown or inactive
     * emails to prevent account enumeration.
     */
    @Transactional
    public void requestReset(String email) {
        String normalizedEmail = AuthenticationService.normalizeEmail(email);
        if (normalizedEmail.isEmpty() || !normalizedEmail.contains("@")) {
            throw new ValidationException("email", "email must be a valid email address.");
        }

        Optional<UserAccount> found = accounts.findByEmail(normalizedEmail);
        if (found.isEmpty()) {
            return;
        }
        UserAccount user = found.get();
        if (user.deletedAt() != null || user.status() == UserStatus.INACTIVE) {
            return;
        }

        issueResetToken(user, user.id(), "PASSWORD_RESET_REQUESTED");
    }

    /** Administrator-triggered password reset (FR-USER-008) without exposing any password. */
    @Transactional
    public void adminTriggerReset(UUID targetUserId) {
        authorization.requireInstitution(com.cie.attainment.auth.permission.Permission.USER_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        UserAccount user = accounts.findById(targetUserId)
                .filter(account -> institutionId.equals(account.institutionId()))
                .orElseThrow(() -> new NotFoundException("User", targetUserId));
        if (user.status() == UserStatus.INACTIVE) {
            throw new ValidationException("userId", "Cannot reset password for an inactive user.");
        }
        issueResetToken(user, actorId, "ADMIN_PASSWORD_RESET_TRIGGERED");
    }

    @Transactional
    public void confirmReset(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ValidationException("token", "Reset token is required.");
        }
        validateNewPassword(newPassword);

        Instant now = clock.instant();
        String hash = sha256Hex(rawToken.strip());
        PasswordResetToken token = resetTokens.findByTokenHash(hash)
                .filter(candidate -> candidate.isUsableAt(now))
                .orElseThrow(() -> new ValidationException(
                        "token", "Reset token is invalid or has expired."));

        UserAccount user = accounts.findById(token.userId())
                .filter(account -> token.institutionId().equals(account.institutionId()))
                .filter(account -> account.deletedAt() == null && account.status() != UserStatus.INACTIVE)
                .orElseThrow(() -> new ValidationException(
                        "token", "Reset token is invalid or has expired."));

        if (!resetTokens.markUsed(token.id(), now, user.id())) {
            throw new ValidationException("token", "Reset token is invalid or has expired.");
        }

        String encoded = passwordEncoder.encode(newPassword);
        userManagement.updatePasswordHash(user.institutionId(), user.id(), encoded, user.id());
        loginAttempts.clearFailuresForUser(user.id());

        audit.record(
                auditContextFactory.forActor(user.institutionId(), user.id()),
                AuditAction.UPDATE,
                "users",
                user.id(),
                Map.of("passwordReset", false),
                Map.of("passwordReset", true),
                "PASSWORD_RESET_COMPLETED");
    }

    public static void validateNewPassword(String password) {
        if (password == null || password.isBlank()) {
            throw new ValidationException("newPassword", "Password must not be blank.");
        }
        if (password.length() < MINIMUM_PASSWORD_LENGTH) {
            throw new ValidationException(
                    "newPassword",
                    "Password must be at least " + MINIMUM_PASSWORD_LENGTH + " characters.");
        }
    }

    private void issueResetToken(UserAccount user, UUID actorId, String reason) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(resetTtl);
        resetTokens.invalidateActiveForUser(user.id(), now, actorId);

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        String ipAddress = auditContextFactory.current().ipAddress();

        resetTokens.insert(
                UUID.randomUUID(),
                user.institutionId(),
                user.id(),
                tokenHash,
                expiresAt,
                ipAddress,
                actorId);

        audit.record(
                auditContextFactory.forActor(user.institutionId(), actorId),
                AuditAction.OTHER,
                "users",
                user.id(),
                null,
                Map.of("resetRequested", true, "expiresAt", expiresAt.toString()),
                reason);

        notifier.notifyResetRequested(user, rawToken, expiresAt);
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
