package com.cie.attainment.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.UserManagementService.RoleAssignmentCommand;
import com.cie.attainment.auth.UserManagementService.UserWithGrants;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserProfile;
import com.cie.attainment.auth.identity.UserRoleGrantDetail;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.login.LoginAttemptRepository;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserManagementServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID ROLE_FACULTY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Mock
    private UserManagementRepository users;

    @Mock
    private LoginAttemptRepository loginAttempts;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UserManagementService service;

    @BeforeEach
    void setUp() {
        service = new UserManagementService(
                users, loginAttempts, passwordEncoder, authorization, audit);
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
    }

    @Test
    void createNormalizesEmailEncodesPasswordAndAuditsWithoutSecrets() {
        when(users.departmentExists(INSTITUTION_ID, DEPT_ID)).thenReturn(true);
        when(users.existsByEmail(INSTITUTION_ID, "faculty@example.edu")).thenReturn(false);
        when(users.findRoleIdByCode(RoleCode.COURSE_FACULTY)).thenReturn(java.util.Optional.of(ROLE_FACULTY_ID));

        UserProfile stored = new UserProfile(
                UUID.randomUUID(), INSTITUTION_ID, DEPT_ID, "Dr. Rao",
                "faculty@example.edu", null, UserStatus.ACTIVE, false, null, NOW, NOW);
        when(users.findById(eq(INSTITUTION_ID), any())).thenReturn(java.util.Optional.of(stored));
        when(users.findActiveGrants(any())).thenReturn(List.of(new UserRoleGrantDetail(
                UUID.randomUUID(), stored.id(), "COURSE_FACULTY", ScopeType.DEPARTMENT,
                DEPT_ID, null, null, NOW)));

        UserWithGrants created = service.create(
                "  Dr. Rao  ",
                " Faculty@Example.EDU ",
                DEPT_ID,
                " 9876543210 ",
                null,
                "correct-horse-battery",
                List.of(new RoleAssignmentCommand(
                        RoleCode.COURSE_FACULTY, ScopeType.DEPARTMENT, DEPT_ID, null, null)));

        assertThat(created.user().email()).isEqualTo("faculty@example.edu");
        verify(authorization).requireInstitution(Permission.USER_MANAGE);
        verify(users).insert(
                any(),
                eq(INSTITUTION_ID),
                eq(DEPT_ID),
                eq("Dr. Rao"),
                eq("faculty@example.edu"),
                argThat(hash -> hash != null && passwordEncoder.matches("correct-horse-battery", hash)),
                eq("9876543210"),
                eq(UserStatus.ACTIVE),
                eq(ACTOR_ID));
        verify(audit).recordCreate(
                eq("users"),
                eq(stored.id()),
                argThat(payload -> !payload.containsKey("password") && !payload.containsKey("passwordHash")));
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(users.existsByEmail(INSTITUTION_ID, "dup@example.edu")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                "Dup User", "dup@example.edu", null, null, null, null, List.of()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createRejectsInvalidScopeCombination() {
        when(users.existsByEmail(INSTITUTION_ID, "bad@example.edu")).thenReturn(false);

        assertThatThrownBy(() -> service.create(
                "Bad Scope",
                "bad@example.edu",
                null,
                null,
                null,
                null,
                List.of(new RoleAssignmentCommand(
                        RoleCode.SYSTEM_ADMIN, ScopeType.GLOBAL, DEPT_ID, null, null))))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void createRejectsUnknownDepartment() {
        when(users.departmentExists(INSTITUTION_ID, DEPT_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.create(
                "User", "u@example.edu", DEPT_ID, null, null, null, List.of()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateBlocksDeactivatingLastActiveGlobalAdmin() {
        UUID adminId = UUID.randomUUID();
        UserProfile admin = new UserProfile(
                adminId, INSTITUTION_ID, null, "Admin", "admin@example.edu",
                null, UserStatus.ACTIVE, false, null, NOW, NOW);
        when(users.findById(INSTITUTION_ID, adminId)).thenReturn(java.util.Optional.of(admin));
        when(users.findActiveGrants(adminId)).thenReturn(List.of(new UserRoleGrantDetail(
                UUID.randomUUID(), adminId, "SYSTEM_ADMIN", ScopeType.GLOBAL,
                null, null, null, NOW)));
        when(users.countActiveGlobalAdminsExcluding(INSTITUTION_ID, adminId)).thenReturn(0L);

        assertThatThrownBy(() -> service.update(adminId, null, null, null, UserStatus.INACTIVE))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("last active system administrator");
    }

    @Test
    void replaceRolesBlocksRemovingLastActiveGlobalAdmin() {
        UUID adminId = UUID.randomUUID();
        UserProfile admin = new UserProfile(
                adminId, INSTITUTION_ID, null, "Admin", "admin@example.edu",
                null, UserStatus.ACTIVE, false, null, NOW, NOW);
        when(users.findById(INSTITUTION_ID, adminId)).thenReturn(java.util.Optional.of(admin));
        when(users.findActiveGrants(adminId)).thenReturn(List.of(new UserRoleGrantDetail(
                UUID.randomUUID(), adminId, "SYSTEM_ADMIN", ScopeType.GLOBAL,
                null, null, null, NOW)));
        when(users.findRoleIdByCode(RoleCode.HOD_REVIEWER)).thenReturn(java.util.Optional.of(ROLE_FACULTY_ID));
        when(users.departmentExists(INSTITUTION_ID, DEPT_ID)).thenReturn(true);
        when(users.countActiveGlobalAdminsExcluding(INSTITUTION_ID, adminId)).thenReturn(0L);

        assertThatThrownBy(() -> service.replaceRoles(
                adminId,
                List.of(new RoleAssignmentCommand(
                        RoleCode.HOD_REVIEWER, ScopeType.DEPARTMENT, DEPT_ID, null, null))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("last active system administrator");
    }

    @Test
    void unlockActivatesLockedUserClearsFailuresAndAudits() {
        UUID userId = UUID.randomUUID();
        UserProfile locked = new UserProfile(
                userId, INSTITUTION_ID, null, "Locked User", "locked@example.edu",
                null, UserStatus.LOCKED, false, null, NOW, NOW);
        UserProfile unlocked = new UserProfile(
                userId, INSTITUTION_ID, null, "Locked User", "locked@example.edu",
                null, UserStatus.ACTIVE, false, null, NOW, NOW);
        when(users.findById(INSTITUTION_ID, userId))
                .thenReturn(java.util.Optional.of(locked))
                .thenReturn(java.util.Optional.of(unlocked));
        when(users.findActiveGrants(userId)).thenReturn(List.of());

        UserWithGrants result = service.unlock(userId, "Verified identity at helpdesk");

        assertThat(result.user().status()).isEqualTo(UserStatus.ACTIVE);
        verify(users).update(INSTITUTION_ID, userId, null, "Locked User", null, UserStatus.ACTIVE, ACTOR_ID);
        verify(loginAttempts).clearFailuresForUser(userId);
        verify(audit).recordAction(AuditAction.UNLOCK, "users", userId, "Verified identity at helpdesk");
    }

    @Test
    void unlockRejectsInactiveAccount() {
        UUID userId = UUID.randomUUID();
        UserProfile inactive = new UserProfile(
                userId, INSTITUTION_ID, null, "Inactive", "inactive@example.edu",
                null, UserStatus.INACTIVE, false, null, NOW, NOW);
        when(users.findById(INSTITUTION_ID, userId)).thenReturn(java.util.Optional.of(inactive));

        assertThatThrownBy(() -> service.unlock(userId, "reason"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void updateOwnProfileUpdatesNameAndPhoneAndAudits() {
        UserProfile existing = new UserProfile(
                ACTOR_ID, INSTITUTION_ID, DEPT_ID, "Old Name", "self@example.edu",
                "111", UserStatus.ACTIVE, false, null, NOW, NOW);
        UserProfile updated = new UserProfile(
                ACTOR_ID, INSTITUTION_ID, DEPT_ID, "New Name", "self@example.edu",
                "222", UserStatus.ACTIVE, false, null, NOW, NOW);
        when(users.findById(INSTITUTION_ID, ACTOR_ID))
                .thenReturn(java.util.Optional.of(existing))
                .thenReturn(java.util.Optional.of(updated));
        when(users.findActiveGrants(ACTOR_ID)).thenReturn(List.of());

        UserProfile result = service.updateOwnProfile("  New Name  ", " 222 ");

        assertThat(result.fullName()).isEqualTo("New Name");
        verify(users).update(INSTITUTION_ID, ACTOR_ID, DEPT_ID, "New Name", "222", UserStatus.ACTIVE, ACTOR_ID);
        verify(audit).recordUpdate(eq("users"), eq(ACTOR_ID), any(), any(), eq("SELF_PROFILE_UPDATED"));
    }
}
