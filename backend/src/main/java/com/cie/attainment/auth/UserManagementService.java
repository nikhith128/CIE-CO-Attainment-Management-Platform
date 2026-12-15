package com.cie.attainment.auth;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserProfile;
import com.cie.attainment.auth.identity.UserRoleGrantDetail;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.password.PasswordService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User and role-grant administration (FR-USER-001 through FR-USER-007).
 *
 * <p>All operations require institution-wide {@link Permission#USER_MANAGE}, keep every query scoped
 * to the caller's institution, enforce {@code ck_user_role_scope} invariants, protect the last
 * active {@code SYSTEM_ADMIN}, and audit every mutation without ever copying credentials.</p>
 */
@Service
public class UserManagementService {

    static final String USERS_ENTITY = "users";
    static final String USER_ROLE_ENTITY = "user_role";
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_PHONE_LENGTH = 30;

    public record RoleAssignmentCommand(
            RoleCode role,
            ScopeType scopeType,
            UUID departmentId,
            UUID courseId,
            UUID sectionId) {
    }

    public record UserWithGrants(UserProfile user, List<UserRoleGrantDetail> grants) {
    }

    private record ResolvedGrant(
            RoleCode role,
            UUID roleId,
            ScopeType scopeType,
            UUID departmentId,
            UUID courseId,
            UUID sectionId) {
    }

    private final UserManagementRepository users;
    private final LoginAttemptRepository loginAttempts;
    private final PasswordEncoder passwordEncoder;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public UserManagementService(
            UserManagementRepository users,
            LoginAttemptRepository loginAttempts,
            PasswordEncoder passwordEncoder,
            AuthorizationService authorization,
            AuditService audit) {
        this.users = users;
        this.loginAttempts = loginAttempts;
        this.passwordEncoder = passwordEncoder;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<UserWithGrants> list(
            String search,
            RoleCode role,
            UUID departmentId,
            UserStatus status,
            Pageable pageable) {

        authorization.requireInstitution(Permission.USER_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();

        Page<UserProfile> page = users.findPage(
                institutionId, search, role, departmentId, status, pageable);
        List<UUID> userIds = page.getContent().stream().map(UserProfile::id).toList();
        Map<UUID, List<UserRoleGrantDetail>> grantsByUser = users.findActiveGrantsForUsers(userIds);
        return page.map(profile -> new UserWithGrants(
                profile, grantsByUser.getOrDefault(profile.id(), List.of())));
    }

    @Transactional(readOnly = true)
    public UserWithGrants get(UUID userId) {
        authorization.requireInstitution(Permission.USER_MANAGE);
        if (userId == null) {
            throw new ValidationException("userId", "userId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UserProfile profile = users.findById(institutionId, userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
        return new UserWithGrants(profile, users.findActiveGrants(userId));
    }

    @Transactional
    public UserWithGrants create(
            String fullName,
            String email,
            UUID departmentId,
            String phone,
            UserStatus status,
            String rawPassword,
            List<RoleAssignmentCommand> roles) {

        authorization.requireInstitution(Permission.USER_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        String normalizedName = normalizeName(fullName);
        String normalizedEmail = normalizeAndValidateEmail(email);
        String normalizedPhone = normalizeOptionalPhone(phone);
        UserStatus resolvedStatus = status == null ? UserStatus.ACTIVE : status;

        if (departmentId != null && !users.departmentExists(institutionId, departmentId)) {
            throw new NotFoundException("Department", departmentId);
        }

        String passwordHash = null;
        if (rawPassword != null && !rawPassword.isBlank()) {
            PasswordService.validateNewPassword(rawPassword);
            passwordHash = passwordEncoder.encode(rawPassword);
        }

        if (users.existsByEmail(institutionId, normalizedEmail)) {
            throw new ConflictException("A user with this email already exists.");
        }

        List<ResolvedGrant> resolvedGrants = validateAndResolveGrants(institutionId, roles);

        UUID userId = UUID.randomUUID();
        try {
            users.insert(
                    userId,
                    institutionId,
                    departmentId,
                    normalizedName,
                    normalizedEmail,
                    passwordHash,
                    normalizedPhone,
                    resolvedStatus,
                    actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("A user with this email already exists.");
        }

        for (ResolvedGrant grant : resolvedGrants) {
            users.insertRoleGrant(
                    UUID.randomUUID(),
                    userId,
                    grant.roleId(),
                    grant.scopeType(),
                    grant.departmentId(),
                    grant.courseId(),
                    grant.sectionId(),
                    actorId);
        }

        UserProfile saved = users.findById(institutionId, userId)
                .orElseThrow(() -> new IllegalStateException("Inserted user could not be read back"));
        List<UserRoleGrantDetail> savedGrants = users.findActiveGrants(userId);
        audit.recordCreate(USERS_ENTITY, saved.id(), userSnapshot(saved, savedGrants));
        return new UserWithGrants(saved, savedGrants);
    }

    @Transactional
    public UserWithGrants update(
            UUID userId,
            String fullName,
            UUID departmentId,
            String phone,
            UserStatus status) {

        authorization.requireInstitution(Permission.USER_MANAGE);
        if (userId == null) {
            throw new ValidationException("userId", "userId is required.");
        }
        if (fullName == null && departmentId == null && phone == null && status == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        UserProfile existing = users.findById(institutionId, userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
        List<UserRoleGrantDetail> existingGrants = users.findActiveGrants(userId);

        String updatedName = fullName == null ? existing.fullName() : normalizeName(fullName);
        UUID updatedDepartment = departmentId == null ? existing.departmentId() : departmentId;
        if (departmentId != null && !users.departmentExists(institutionId, departmentId)) {
            throw new NotFoundException("Department", departmentId);
        }
        String updatedPhone = phone == null ? existing.phone() : normalizeOptionalPhone(phone);
        UserStatus updatedStatus = status == null ? existing.status() : status;

        if (existing.status() == UserStatus.ACTIVE
                && updatedStatus != UserStatus.ACTIVE
                && hasActiveGlobalAdmin(existingGrants)
                && users.countActiveGlobalAdminsExcluding(institutionId, userId) == 0) {
            throw new ConflictException(
                    "Cannot deactivate or lock the last active system administrator.");
        }

        users.update(
                institutionId,
                userId,
                updatedDepartment,
                updatedName,
                updatedPhone,
                updatedStatus,
                actorId);

        UserProfile saved = users.findById(institutionId, userId)
                .orElseThrow(() -> new IllegalStateException("Updated user could not be read back"));
        audit.recordUpdate(
                USERS_ENTITY,
                saved.id(),
                userSnapshot(existing, existingGrants),
                userSnapshot(saved, existingGrants),
                null);
        return new UserWithGrants(saved, existingGrants);
    }

    @Transactional
    public List<UserRoleGrantDetail> replaceRoles(
            UUID userId, List<RoleAssignmentCommand> commands) {

        authorization.requireInstitution(Permission.USER_MANAGE);
        if (userId == null) {
            throw new ValidationException("userId", "userId is required.");
        }
        if (commands == null) {
            throw new ValidationException("roles", "roles list is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        UserProfile user = users.findById(institutionId, userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
        List<UserRoleGrantDetail> beforeGrants = users.findActiveGrants(userId);
        List<ResolvedGrant> resolved = validateAndResolveGrants(institutionId, commands);

        boolean hadGlobalAdmin = hasActiveGlobalAdmin(beforeGrants);
        boolean keepsGlobalAdmin = resolved.stream()
                .anyMatch(g -> g.role() == RoleCode.SYSTEM_ADMIN && g.scopeType() == ScopeType.GLOBAL);

        if (user.status() == UserStatus.ACTIVE
                && hadGlobalAdmin
                && !keepsGlobalAdmin
                && users.countActiveGlobalAdminsExcluding(institutionId, userId) == 0) {
            throw new ConflictException(
                    "Cannot remove the SYSTEM_ADMIN role from the last active system administrator.");
        }

        users.revokeAllActiveGrants(userId, actorId);
        for (ResolvedGrant grant : resolved) {
            users.insertRoleGrant(
                    UUID.randomUUID(),
                    userId,
                    grant.roleId(),
                    grant.scopeType(),
                    grant.departmentId(),
                    grant.courseId(),
                    grant.sectionId(),
                    actorId);
        }

        List<UserRoleGrantDetail> afterGrants = users.findActiveGrants(userId);
        audit.recordUpdate(
                USER_ROLE_ENTITY,
                userId,
                Map.of("userId", userId, "grants", grantSnapshots(beforeGrants)),
                Map.of("userId", userId, "grants", grantSnapshots(afterGrants)),
                null);
        return afterGrants;
    }

    @Transactional
    public UserWithGrants unlock(UUID userId, String reason) {
        authorization.requireInstitution(Permission.USER_MANAGE);
        if (userId == null) {
            throw new ValidationException("userId", "userId is required.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        UserProfile existing = users.findById(institutionId, userId)
                .orElseThrow(() -> new NotFoundException("User", userId));

        if (existing.status() == UserStatus.INACTIVE) {
            throw new ConflictException(
                    "Inactive user accounts cannot be unlocked; activate the account instead.");
        }

        if (existing.status() == UserStatus.LOCKED) {
            users.update(
                    institutionId,
                    userId,
                    existing.departmentId(),
                    existing.fullName(),
                    existing.phone(),
                    UserStatus.ACTIVE,
                    actorId);
        }
        loginAttempts.clearFailuresForUser(userId);

        String trimmedReason = reason == null || reason.isBlank() ? null : reason.strip();
        audit.recordAction(AuditAction.UNLOCK, USERS_ENTITY, userId, trimmedReason);

        UserProfile saved = users.findById(institutionId, userId)
                .orElseThrow(() -> new IllegalStateException("Unlocked user could not be read back"));
        return new UserWithGrants(saved, users.findActiveGrants(userId));
    }

    /** Self-service profile update for the authenticated caller (FR-AUTH-005). */
    @Transactional
    public UserProfile updateOwnProfile(String fullName, String phone) {
        if (fullName == null && phone == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID userId = authorization.currentUserId();

        UserProfile existing = users.findById(institutionId, userId)
                .orElseThrow(() -> new NotFoundException("User", userId));

        String updatedName = fullName == null ? existing.fullName() : normalizeName(fullName);
        String updatedPhone = phone == null ? existing.phone() : normalizeOptionalPhone(phone);

        users.update(
                institutionId,
                userId,
                existing.departmentId(),
                updatedName,
                updatedPhone,
                existing.status(),
                userId);

        UserProfile saved = users.findById(institutionId, userId)
                .orElseThrow(() -> new IllegalStateException("Updated profile could not be read back"));
        List<UserRoleGrantDetail> grants = users.findActiveGrants(userId);
        audit.recordUpdate(
                USERS_ENTITY,
                userId,
                userSnapshot(existing, grants),
                userSnapshot(saved, grants),
                "SELF_PROFILE_UPDATED");
        return saved;
    }

    private List<ResolvedGrant> validateAndResolveGrants(
            UUID institutionId, List<RoleAssignmentCommand> commands) {

        if (commands == null || commands.isEmpty()) {
            return List.of();
        }
        Set<RoleAssignmentCommand> seen = new HashSet<>();
        java.util.ArrayList<ResolvedGrant> resolved = new java.util.ArrayList<>(commands.size());
        for (int i = 0; i < commands.size(); i++) {
            final int roleIndex = i;
            RoleAssignmentCommand cmd = commands.get(i);
            if (cmd == null) {
                throw new ValidationException("roles[" + roleIndex + "]", "Role assignment must not be null.");
            }
            if (cmd.role() == null) {
                throw new ValidationException("roles[" + roleIndex + "].role", "role is required.");
            }
            if (cmd.scopeType() == null) {
                throw new ValidationException("roles[" + roleIndex + "].scopeType", "scopeType is required.");
            }
            if (!seen.add(cmd)) {
                throw new ValidationException("roles[" + roleIndex + "]", "Duplicate role assignment.");
            }
            validateScopeTarget(institutionId, roleIndex, cmd);
            UUID roleId = users.findRoleIdByCode(cmd.role())
                    .orElseThrow(() -> new ValidationException(
                            "roles[" + roleIndex + "].role", "Role '" + cmd.role() + "' is not configured."));
            resolved.add(new ResolvedGrant(
                    cmd.role(),
                    roleId,
                    cmd.scopeType(),
                    cmd.departmentId(),
                    cmd.courseId(),
                    cmd.sectionId()));
        }
        return resolved;
    }

    private void validateScopeTarget(UUID institutionId, int index, RoleAssignmentCommand cmd) {
        String prefix = "roles[" + index + "]";
        switch (cmd.scopeType()) {
            case GLOBAL -> {
                if (cmd.departmentId() != null || cmd.courseId() != null || cmd.sectionId() != null) {
                    throw new ValidationException(
                            prefix, "GLOBAL scope must not specify departmentId, courseId or sectionId.");
                }
            }
            case DEPARTMENT -> {
                if (cmd.departmentId() == null || cmd.courseId() != null || cmd.sectionId() != null) {
                    throw new ValidationException(
                            prefix, "DEPARTMENT scope requires departmentId and no courseId or sectionId.");
                }
                if (!users.departmentExists(institutionId, cmd.departmentId())) {
                    throw new NotFoundException("Department", cmd.departmentId());
                }
            }
            case COURSE -> {
                if (cmd.courseId() == null || cmd.departmentId() != null || cmd.sectionId() != null) {
                    throw new ValidationException(
                            prefix, "COURSE scope requires courseId and no departmentId or sectionId.");
                }
                if (!users.courseExists(institutionId, cmd.courseId())) {
                    throw new NotFoundException("Course", cmd.courseId());
                }
            }
            case SECTION -> {
                if (cmd.courseId() == null || cmd.sectionId() == null || cmd.departmentId() != null) {
                    throw new ValidationException(
                            prefix, "SECTION scope requires courseId and sectionId and no departmentId.");
                }
                if (!users.sectionExistsForCourse(institutionId, cmd.courseId(), cmd.sectionId())) {
                    throw new NotFoundException("Section", cmd.sectionId());
                }
            }
        }
    }

    private static boolean hasActiveGlobalAdmin(List<UserRoleGrantDetail> grants) {
        return grants.stream().anyMatch(grant ->
                RoleCode.SYSTEM_ADMIN.name().equals(grant.roleCode())
                        && grant.scopeType() == ScopeType.GLOBAL);
    }

    private static String normalizeName(String fullName) {
        String normalized = TextNormalizer.required(fullName, "fullName");
        if (normalized.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(
                    "fullName", "fullName must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return normalized;
    }

    private static String normalizeAndValidateEmail(String email) {
        String normalized = AuthenticationService.normalizeEmail(email);
        if (normalized.isEmpty()) {
            throw new ValidationException("email", "email must not be blank.");
        }
        if (normalized.length() > MAX_EMAIL_LENGTH
                || normalized.contains(" ")
                || normalized.indexOf('@') <= 0
                || normalized.indexOf('@') == normalized.length() - 1) {
            throw new ValidationException("email", "email must be a valid email address.");
        }
        return normalized;
    }

    private static String normalizeOptionalPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.strip();
        if (trimmed.length() > MAX_PHONE_LENGTH) {
            throw new ValidationException(
                    "phone", "phone must be at most " + MAX_PHONE_LENGTH + " characters.");
        }
        return trimmed;
    }

    private static Map<String, Object> userSnapshot(
            UserProfile profile, List<UserRoleGrantDetail> grants) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", profile.id());
        map.put("institutionId", profile.institutionId());
        map.put("departmentId", profile.departmentId());
        map.put("fullName", profile.fullName());
        map.put("email", profile.email());
        map.put("phone", profile.phone());
        map.put("status", profile.status().name());
        map.put("grants", grantSnapshots(grants));
        return map;
    }

    private static List<Map<String, Object>> grantSnapshots(List<UserRoleGrantDetail> grants) {
        return grants.stream()
                .map(grant -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("roleCode", grant.roleCode());
                    map.put("scopeType", grant.scopeType().name());
                    map.put("departmentId", grant.departmentId());
                    map.put("courseId", grant.courseId());
                    map.put("sectionId", grant.sectionId());
                    return map;
                })
                .toList();
    }
}
