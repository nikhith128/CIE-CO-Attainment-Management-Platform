package com.cie.attainment.auth.identity;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for user account administration and role grants. */
public interface UserManagementRepository {

    Page<UserProfile> findPage(
            UUID institutionId,
            String search,
            RoleCode role,
            UUID departmentId,
            UserStatus status,
            Pageable pageable);

    Optional<UserProfile> findById(UUID institutionId, UUID userId);

    boolean existsByEmail(UUID institutionId, String normalizedEmail);

    void insert(
            UUID id,
            UUID institutionId,
            UUID departmentId,
            String fullName,
            String normalizedEmail,
            String passwordHash,
            String phone,
            UserStatus status,
            UUID actorId);

    void update(
            UUID institutionId,
            UUID userId,
            UUID departmentId,
            String fullName,
            String phone,
            UserStatus status,
            UUID actorId);

    void updatePasswordHash(UUID institutionId, UUID userId, String passwordHash, UUID actorId);

    List<UserRoleGrantDetail> findActiveGrants(UUID userId);

    Map<UUID, List<UserRoleGrantDetail>> findActiveGrantsForUsers(Collection<UUID> userIds);

    Optional<UUID> findRoleIdByCode(RoleCode roleCode);

    void revokeAllActiveGrants(UUID userId, UUID actorId);

    void insertRoleGrant(
            UUID grantId,
            UUID userId,
            UUID roleId,
            ScopeType scopeType,
            UUID departmentId,
            UUID courseId,
            UUID sectionId,
            UUID actorId);

    long countActiveGlobalAdminsExcluding(UUID institutionId, UUID excludedUserId);

    boolean departmentExists(UUID institutionId, UUID departmentId);

    boolean courseExists(UUID institutionId, UUID courseId);

    boolean sectionExistsForCourse(UUID institutionId, UUID courseId, UUID sectionId);
}
