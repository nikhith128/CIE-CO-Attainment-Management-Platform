package com.cie.attainment.configuration;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Persistence for {@code calculation_policy_versions}. No business or authorization rules live
 * here.
 */
public interface CalculationPolicyRepository {

    Page<CalculationPolicyVersion> findPage(
            UUID institutionId, PolicyStatus status, Pageable pageable);

    Optional<CalculationPolicyVersion> findById(UUID institutionId, UUID id);

    Optional<CalculationPolicyVersion> findEffectiveApproved(UUID institutionId, LocalDate onDate);

    int maxVersionNo(UUID institutionId);

    List<UUID> findOverlappingApprovedIds(
            UUID institutionId,
            UUID excludePolicyId,
            LocalDate effectiveFrom,
            LocalDate effectiveTo);

    void insertDraft(CalculationPolicyVersion policy, UUID actorId);

    void updateDraft(CalculationPolicyVersion policy, UUID actorId);

    void approve(UUID institutionId, UUID id, UUID approvedBy, Instant approvedAt);

    void retire(UUID institutionId, UUID id, LocalDate effectiveTo, String notes, UUID actorId);
}
