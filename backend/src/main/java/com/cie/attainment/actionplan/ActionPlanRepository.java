package com.cie.attainment.actionplan;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ActionPlanRepository {

    Page<ActionPlan> findPageByCourse(
            UUID institutionId, UUID courseId, ActionPlanStatus status, UUID academicYearId, Pageable pageable);

    Page<ActionPlan> findPageByDepartment(
            UUID institutionId, UUID departmentId, ActionPlanStatus status, UUID academicYearId, Pageable pageable);

    Optional<ActionPlan> findById(UUID institutionId, UUID planId);

    void insertPlan(ActionPlan plan, UUID actorId);

    void updatePlan(ActionPlan plan, UUID actorId);

    List<ActionPlanAction> findActions(UUID actionPlanId);

    Optional<ActionPlanAction> findAction(UUID actionPlanId, UUID actionId);

    boolean existsActionSequence(UUID actionPlanId, int sequenceNo, UUID excludeActionId);

    void insertAction(ActionPlanAction action, UUID actorId);

    void updateAction(ActionPlanAction action, UUID actorId);
}
