package com.cie.attainment.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CourseOutcomeServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();

    @Mock
    private CourseOutcomeRepository outcomes;

    @Mock
    private CourseRepository courses;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private CourseOutcomeService service;

    @BeforeEach
    void setUp() {
        service = new CourseOutcomeService(outcomes, courses, authorization, audit);
    }

    @Test
    void createAutoAssignsNextNumberSupportsConfigurableCoCountAndAudits() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(outcomes.maxCoNumber(COURSE_ID)).thenReturn(5);
        when(outcomes.existsByCode(COURSE_ID, "CO6")).thenReturn(false);
        when(outcomes.existsByNumber(COURSE_ID, 6)).thenReturn(false);

        ArgumentCaptor<CourseOutcome> inserted = ArgumentCaptor.forClass(CourseOutcome.class);
        when(outcomes.findById(eq(INSTITUTION_ID), any())).thenAnswer(inv -> Optional.of(
                new CourseOutcome(
                        inv.getArgument(1), COURSE_ID, 6, "CO6",
                        "Design concurrent modules", new BigDecimal("60.00"),
                        Instant.now(), Instant.now())));

        CourseOutcome created = service.create(
                COURSE_ID, " co6 ", null, " Design concurrent modules ", new BigDecimal("60.00"));

        verify(authorization).requireCourse(Permission.COURSE_UPDATE, COURSE_ID, DEPARTMENT_ID);
        verify(outcomes).insert(inserted.capture(), eq(ACTOR_ID));
        assertThat(inserted.getValue().coNumber()).isEqualTo(6);
        assertThat(inserted.getValue().coCode()).isEqualTo("CO6");
        verify(audit).recordCreate(eq("course_outcomes"), eq(created.id()), any());
    }

    @Test
    void createRejectsDuplicateCodeOrNumberAndInvalidRanges() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));

        assertThatThrownBy(() -> service.create(COURSE_ID, "CO1", 21, "Statement", null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("coNumber");

        assertThatThrownBy(() -> service.create(
                COURSE_ID, "CO1", 1, "Statement", new BigDecimal("100.01")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("targetValue");

        when(outcomes.existsByCode(COURSE_ID, "CO1")).thenReturn(true);
        assertThatThrownBy(() -> service.create(COURSE_ID, "co1", 1, "Statement", null))
                .isInstanceOf(ConflictException.class);

        when(outcomes.existsByCode(COURSE_ID, "CO2")).thenReturn(false);
        when(outcomes.existsByNumber(COURSE_ID, 1)).thenReturn(true);
        assertThatThrownBy(() -> service.create(COURSE_ID, "CO2", 1, "Statement", null))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }

    @Test
    void reorderSwapsNumbersAndCodesCollisionFreeThroughFreeSlotAndTempTokens() {
        UUID co1Id = UUID.randomUUID();
        UUID co2Id = UUID.randomUUID();
        CourseOutcome co1 = outcome(co1Id, 1, "CO1");
        CourseOutcome co2 = outcome(co2Id, 2, "CO2");
        CourseOutcome co1After = outcome(co1Id, 2, "CO2");
        CourseOutcome co2After = outcome(co2Id, 1, "CO1");

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(outcomes.findAllByCourse(INSTITUTION_ID, COURSE_ID))
                .thenReturn(List.of(co1, co2))
                .thenReturn(List.of(co2After, co1After));

        List<CourseOutcome> result = service.reorder(
                COURSE_ID,
                List.of(
                        new CourseOutcomeService.ReorderCommand(co1Id, 2, "co2"),
                        new CourseOutcomeService.ReorderCommand(co2Id, 1, "co1")));

        assertThat(result).containsExactly(co2After, co1After);

        InOrder order = inOrder(outcomes);
        order.verify(outcomes).updateCodeOnly(co1Id, "__TMP_" + co1Id, ACTOR_ID);
        order.verify(outcomes).updateCodeOnly(co2Id, "__TMP_" + co2Id, ACTOR_ID);
        // Free slot 20 breaks the 1 <-> 2 cycle without ever leaving [1..20].
        order.verify(outcomes).updateNumberOnly(co1Id, 20, ACTOR_ID);
        order.verify(outcomes).updateNumberOnly(co2Id, 1, ACTOR_ID);
        order.verify(outcomes).updateNumberOnly(co1Id, 2, ACTOR_ID);
        order.verify(outcomes).updateCodeOnly(co1Id, "CO2", ACTOR_ID);
        order.verify(outcomes).updateCodeOnly(co2Id, "CO1", ACTOR_ID);

        verify(audit).recordUpdate(eq("course_outcomes"), eq(co1Id), any(), any(), eq("REORDER"));
        verify(audit).recordUpdate(eq("course_outcomes"), eq(co2Id), any(), any(), eq("REORDER"));
    }

    @Test
    void reorderRejectsMissingItemsDuplicateTargetsAndUnknownOutcomeIds() {
        UUID co1Id = UUID.randomUUID();
        UUID co2Id = UUID.randomUUID();
        CourseOutcome co1 = outcome(co1Id, 1, "CO1");
        CourseOutcome co2 = outcome(co2Id, 2, "CO2");

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(outcomes.findAllByCourse(INSTITUTION_ID, COURSE_ID))
                .thenReturn(List.of(co1, co2));

        assertThatThrownBy(() -> service.reorder(
                COURSE_ID,
                List.of(new CourseOutcomeService.ReorderCommand(co1Id, 1, "CO1"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("All active course outcomes");

        assertThatThrownBy(() -> service.reorder(
                COURSE_ID,
                List.of(
                        new CourseOutcomeService.ReorderCommand(co1Id, 1, "CO1"),
                        new CourseOutcomeService.ReorderCommand(co2Id, 1, "CO2"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Duplicate coNumber");

        assertThatThrownBy(() -> service.reorder(
                COURSE_ID,
                List.of(
                        new CourseOutcomeService.ReorderCommand(co1Id, 1, "CO1"),
                        new CourseOutcomeService.ReorderCommand(UUID.randomUUID(), 2, "CO2"))))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void reorderRejectsInPlaceCycleWhenAllTwentySlotsAreOccupied() {
        List<CourseOutcome> twenty = new ArrayList<>();
        List<CourseOutcomeService.ReorderCommand> commands = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            UUID id = UUID.randomUUID();
            twenty.add(outcome(id, i, "CO" + i));
            int rotated = (i % 20) + 1;
            commands.add(new CourseOutcomeService.ReorderCommand(id, rotated, null));
        }

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, COURSE_ID)).thenReturn(Optional.of(course()));
        when(outcomes.findAllByCourse(INSTITUTION_ID, COURSE_ID)).thenReturn(twenty);

        assertThatThrownBy(() -> service.reorder(COURSE_ID, commands))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("20 slots");
    }

    private static Course course() {
        return new Course(
                COURSE_ID, DEPARTMENT_ID, "1BCS302", "OOPJ",
                new BigDecimal("4.00"), "IPCC", null, Instant.now(), Instant.now());
    }

    private static CourseOutcome outcome(UUID id, int number, String code) {
        return new CourseOutcome(
                id, COURSE_ID, number, code, "Statement " + code,
                null, Instant.now(), Instant.now());
    }
}
