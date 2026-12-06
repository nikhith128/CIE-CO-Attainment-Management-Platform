package com.cie.attainment.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.PolicyException;
import com.cie.attainment.common.error.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CalculationPolicyServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID POLICY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-07T02:00:00Z");

    @Mock
    private CalculationPolicyRepository policies;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private CalculationPolicyService service;

    @BeforeEach
    void setUp() {
        service = new CalculationPolicyService(
                policies, authorization, audit, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createDraftIncrementsVersionNoValidatesAndAudits() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(policies.maxVersionNo(INSTITUTION_ID)).thenReturn(2);

        ArgumentCaptor<CalculationPolicyVersion> inserted =
                ArgumentCaptor.forClass(CalculationPolicyVersion.class);
        when(policies.findById(eq(INSTITUTION_ID), any()))
                .thenAnswer(inv -> Optional.of(policy(inv.getArgument(1), 3, PolicyStatus.DRAFT)));

        CalculationPolicyVersion created = service.createDraft(validCommand());

        verify(authorization).requireInstitution(Permission.CONFIG_MANAGE);
        verify(policies).insertDraft(inserted.capture(), eq(ACTOR_ID));
        assertThat(inserted.getValue().versionNo()).isEqualTo(3);
        assertThat(inserted.getValue().status()).isEqualTo(PolicyStatus.DRAFT);
        verify(audit).recordCreate(eq("calculation_policy_versions"), eq(created.id()), any());
    }

    @Test
    void updateDraftRejectsFrozenApprovedPolicyAndEmptyPatch() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(policies.findById(INSTITUTION_ID, POLICY_ID))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.APPROVED)));

        assertThatThrownBy(() -> service.updateDraft(POLICY_ID, validCommand()))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_IN_USE);

        when(policies.findById(INSTITUTION_ID, POLICY_ID))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.DRAFT)));
        CalculationPolicyService.PolicyDraftCommand empty =
                new CalculationPolicyService.PolicyDraftCommand(
                        null, null, null, null, null, null, null, null, null, null,
                        null, null, null, null, null, null, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.updateDraft(POLICY_ID, empty))
                .isInstanceOf(ValidationException.class);

        verifyNoInteractions(audit);
    }

    @Test
    void validateReportsOverlappingApprovedPoliciesWithoutMutating() {
        UUID overlappingId = UUID.randomUUID();
        CalculationPolicyVersion draft = policy(POLICY_ID, 2, PolicyStatus.DRAFT);
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(policies.findById(INSTITUTION_ID, POLICY_ID)).thenReturn(Optional.of(draft));
        when(policies.findOverlappingApprovedIds(
                INSTITUTION_ID, POLICY_ID, draft.effectiveFrom(), draft.effectiveTo()))
                .thenReturn(List.of(overlappingId));

        PolicyValidationResult result = service.validate(POLICY_ID);

        assertThat(result.valid()).isFalse();
        assertThat(result.overlappingApprovedPolicyIds()).containsExactly(overlappingId);
        assertThat(result.issues()).extracting(d -> d.code())
                .contains(ErrorCode.POLICY_ALREADY_ACTIVE.name());
        verifyNoInteractions(audit);
    }

    @Test
    void approveBlocksOverlapsAndApprovesValidNonOverlappingDraft() {
        CalculationPolicyVersion draft = policy(POLICY_ID, 2, PolicyStatus.DRAFT);
        CalculationPolicyVersion approved = policy(POLICY_ID, 2, PolicyStatus.APPROVED);

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(policies.findById(INSTITUTION_ID, POLICY_ID))
                .thenReturn(Optional.of(draft))
                .thenReturn(Optional.of(draft))
                .thenReturn(Optional.of(approved));

        UUID conflictingId = UUID.randomUUID();
        when(policies.findOverlappingApprovedIds(
                INSTITUTION_ID, POLICY_ID, draft.effectiveFrom(), draft.effectiveTo()))
                .thenReturn(List.of(conflictingId))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.approve(POLICY_ID))
                .isInstanceOf(PolicyException.class)
                .extracting(ex -> ((PolicyException) ex).errorCode())
                .isEqualTo(ErrorCode.POLICY_ALREADY_ACTIVE);

        CalculationPolicyVersion result = service.approve(POLICY_ID);

        verify(authorization, org.mockito.Mockito.times(2))
                .requireInstitution(Permission.CONFIG_APPROVE);
        verify(policies).approve(INSTITUTION_ID, POLICY_ID, ACTOR_ID, NOW);
        verify(audit).record(
                eq(AuditAction.APPROVE),
                eq("calculation_policy_versions"),
                eq(POLICY_ID),
                any(),
                any(),
                eq("Approved calculation policy version 2"));
        assertThat(result.status()).isEqualTo(PolicyStatus.APPROVED);
    }

    @Test
    void retireClosesApprovedPolicyAndRejectsDraftOrInvalidDate() {
        CalculationPolicyVersion approved = policy(POLICY_ID, 1, PolicyStatus.APPROVED);
        CalculationPolicyVersion retired = policy(POLICY_ID, 1, PolicyStatus.RETIRED);
        LocalDate end = LocalDate.of(2027, 5, 31);

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(policies.findById(INSTITUTION_ID, POLICY_ID))
                .thenReturn(Optional.of(policy(POLICY_ID, 1, PolicyStatus.DRAFT)))
                .thenReturn(Optional.of(approved))
                .thenReturn(Optional.of(approved))
                .thenReturn(Optional.of(retired));

        assertThatThrownBy(() -> service.retire(POLICY_ID, end, "Done"))
                .isInstanceOf(ConflictException.class);

        assertThatThrownBy(() -> service.retire(POLICY_ID, LocalDate.of(2026, 7, 31), "Bad"))
                .isInstanceOf(ValidationException.class);

        CalculationPolicyVersion result = service.retire(POLICY_ID, end, "Superseded");
        verify(policies).retire(INSTITUTION_ID, POLICY_ID, end, "Superseded", ACTOR_ID);
        verify(audit).recordUpdate(
                eq("calculation_policy_versions"), eq(POLICY_ID), any(), any(), eq("RETIRE"));
        assertThat(result.status()).isEqualTo(PolicyStatus.RETIRED);
    }

    private static CalculationPolicyService.PolicyDraftCommand validCommand() {
        return new CalculationPolicyService.PolicyDraftCommand(
                "2026-27 Policy",
                new BigDecimal("50.00"),
                new BigDecimal("50.00"),
                new BigDecimal("90.00"),
                new BigDecimal("10.00"),
                new BigDecimal("60.00"),
                new BigDecimal("50.00"),
                new BigDecimal("60.00"),
                new BigDecimal("70.00"),
                PolicyRoundingMode.ROUNDUP,
                2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of("source", "CIE_I_SEE", "max_marks", 50),
                PoPsoCombineRule.SEPARATE,
                CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(),
                LocalDate.of(2026, 8, 1),
                null,
                "Initial draft");
    }

    private static CalculationPolicyVersion policy(UUID id, int versionNo, PolicyStatus status) {
        return new CalculationPolicyVersion(
                id,
                INSTITUTION_ID,
                versionNo,
                "2026-27 Policy",
                status,
                new BigDecimal("50.00"),
                new BigDecimal("50.00"),
                new BigDecimal("90.00"),
                new BigDecimal("10.00"),
                new BigDecimal("60.00"),
                new BigDecimal("50.00"),
                new BigDecimal("60.00"),
                new BigDecimal("70.00"),
                PolicyRoundingMode.ROUNDUP,
                2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of("source", "CIE_I_SEE", "max_marks", 50),
                PoPsoCombineRule.SEPARATE,
                CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(),
                LocalDate.of(2026, 8, 1),
                null,
                status == PolicyStatus.DRAFT ? null : ACTOR_ID,
                status == PolicyStatus.DRAFT ? null : NOW,
                "Initial draft",
                NOW,
                NOW);
    }
}
