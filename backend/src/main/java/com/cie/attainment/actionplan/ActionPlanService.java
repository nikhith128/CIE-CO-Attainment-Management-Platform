package com.cie.attainment.actionplan;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AccessContext;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ForbiddenException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.notification.NotificationService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Action plan lifecycle, action items tracking, and HOD review workflow with separation of duties. */
@Service
public class ActionPlanService {

    private final ActionPlanRepository plans;
    private final CourseRepository courses;
    private final DepartmentRepository departments;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final CourseOutcomeRepository courseOutcomes;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final NotificationService notifications;
    private final Clock clock;

    public ActionPlanService(
            ActionPlanRepository plans,
            CourseRepository courses,
            DepartmentRepository departments,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            CourseOutcomeRepository courseOutcomes,
            AuthorizationService authorization,
            AuditService audit,
            NotificationService notifications,
            Clock clock) {
        this.plans = plans;
        this.courses = courses;
        this.departments = departments;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.courseOutcomes = courseOutcomes;
        this.authorization = authorization;
        this.audit = audit;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ActionPlan> listByCourse(
            UUID courseId, ActionPlanStatus status, UUID academicYearId, Pageable pageable) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireAny(
                Permission.ACTIONPLAN_READ,
                AccessContext.course(course.id(), course.departmentId()),
                Permission.ACTIONPLAN_READ_DEPARTMENT,
                AccessContext.department(course.departmentId()));
        return plans.findPageByCourse(institutionId, course.id(), status, academicYearId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ActionPlan> listByDepartment(
            UUID departmentId, ActionPlanStatus status, UUID academicYearId, Pageable pageable) {
        UUID institutionId = authorization.currentInstitutionId();
        departments.findById(institutionId, departmentId)
                .orElseThrow(() -> new NotFoundException("Department", departmentId));
        authorization.requireDepartment(Permission.ACTIONPLAN_READ_DEPARTMENT, departmentId);
        return plans.findPageByDepartment(institutionId, departmentId, status, academicYearId, pageable);
    }

    @Transactional(readOnly = true)
    public ActionPlanDetails get(UUID planId) {
        ActionPlan plan = loadReadable(planId);
        return new ActionPlanDetails(plan, plans.findActions(plan.id()));
    }

    @Transactional
    public ActionPlanDetails create(UUID courseId, CreatePlanCommand cmd) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.ACTIONPLAN_WRITE, course.id(), course.departmentId());

        String title = TextNormalizer.required(cmd.title(), "title");
        validateReferences(
                institutionId,
                course.id(),
                cmd.academicYearId(),
                cmd.semesterId(),
                cmd.courseOutcomeId(),
                cmd.previousPlanId(),
                null);
        validateAiDraftInvariant(cmd.aiGenerated(), cmd.aiMetadata());

        UUID actorId = authorization.currentUserId();
        UUID planId = UUID.randomUUID();
        Instant now = clock.instant();
        BigDecimal gap = computeGap(cmd.targetValue(), cmd.attainedValue());
        ActionPlan created = new ActionPlan(
                planId,
                institutionId,
                course.departmentId(),
                course.id(),
                cmd.academicYearId(),
                cmd.semesterId(),
                cmd.courseOutcomeId(),
                cmd.programOutcomeId(),
                cmd.previousPlanId(),
                cmd.calculationRunId(),
                title,
                cmd.targetValue(),
                cmd.attainedValue(),
                gap,
                TextNormalizer.optional(cmd.observation()),
                ActionPlanStatus.DRAFT,
                actorId,
                null,
                null,
                null,
                cmd.aiGenerated(),
                cmd.sourceMetrics(),
                cmd.aiMetadata(),
                now,
                now);
        plans.insertPlan(created, actorId);
        audit.recordCreate("action_plans", planId, auditPayload(created));
        return new ActionPlanDetails(created, List.of());
    }

    @Transactional
    public ActionPlanDetails update(UUID planId, UpdatePlanCommand cmd) {
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan existing = loadWritablePlan(institutionId, planId);
        if (!existing.status().isEditable()) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Action plan in status '" + existing.status() + "' cannot be edited.");
        }

        String title = TextNormalizer.required(cmd.title(), "title");
        validateReferences(
                institutionId,
                existing.courseId(),
                existing.academicYearId(),
                cmd.semesterId(),
                cmd.courseOutcomeId(),
                cmd.previousPlanId(),
                existing.id());
        validateAiDraftInvariant(cmd.aiGenerated(), cmd.aiMetadata());

        UUID actorId = authorization.currentUserId();
        BigDecimal gap = computeGap(cmd.targetValue(), cmd.attainedValue());
        ActionPlan updated = new ActionPlan(
                existing.id(),
                existing.institutionId(),
                existing.departmentId(),
                existing.courseId(),
                existing.academicYearId(),
                cmd.semesterId(),
                cmd.courseOutcomeId(),
                cmd.programOutcomeId(),
                cmd.previousPlanId(),
                cmd.calculationRunId(),
                title,
                cmd.targetValue(),
                cmd.attainedValue(),
                gap,
                TextNormalizer.optional(cmd.observation()),
                existing.status(),
                existing.authorUserId(),
                existing.reviewerUserId(),
                existing.reviewedAt(),
                existing.reviewComments(),
                cmd.aiGenerated(),
                cmd.sourceMetrics(),
                cmd.aiMetadata(),
                existing.createdAt(),
                clock.instant());
        plans.updatePlan(updated, actorId);
        audit.recordUpdate("action_plans", planId, auditPayload(existing), auditPayload(updated), null);
        return new ActionPlanDetails(updated, plans.findActions(planId));
    }

    @Transactional
    public ActionPlanAction addAction(UUID planId, AddActionCommand cmd) {
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan plan = loadWritablePlan(institutionId, planId);
        if (!plan.status().isEditable()) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Actions can only be added while the action plan is DRAFT or REVISION_REQUESTED.");
        }
        if (cmd.sequenceNo() <= 0) {
            throw new ValidationException("sequenceNo", "sequenceNo must be positive.");
        }
        if (plans.existsActionSequence(plan.id(), cmd.sequenceNo(), null)) {
            throw new ConflictException("An action item with sequenceNo " + cmd.sequenceNo() + " already exists.");
        }
        String actionText = TextNormalizer.required(cmd.actionText(), "actionText");
        ActionItemStatus status = cmd.status() == null ? ActionItemStatus.PENDING : cmd.status();
        Instant now = clock.instant();
        Instant completedAt = status == ActionItemStatus.COMPLETED ? now : null;
        UUID actorId = authorization.currentUserId();

        ActionPlanAction item = new ActionPlanAction(
                UUID.randomUUID(),
                plan.id(),
                cmd.sequenceNo(),
                actionText,
                cmd.ownerUserId(),
                cmd.dueDate(),
                status,
                TextNormalizer.optional(cmd.actionTaken()),
                TextNormalizer.optional(cmd.changeObserved()),
                completedAt,
                now,
                now);
        plans.insertAction(item, actorId);
        audit.recordCreate("action_plan_actions", item.id(), Map.of(
                "actionPlanId", plan.id().toString(),
                "sequenceNo", item.sequenceNo(),
                "status", item.status().name()));
        return item;
    }

    @Transactional
    public ActionPlanAction updateAction(UUID planId, UUID actionId, UpdateActionCommand cmd) {
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan plan = loadWritablePlan(institutionId, planId);
        ActionPlanAction existing = plans.findAction(plan.id(), actionId)
                .orElseThrow(() -> new NotFoundException("Action item", actionId));

        if (plan.status() == ActionPlanStatus.SUBMITTED || plan.status() == ActionPlanStatus.CLOSED) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Actions cannot be modified when plan status is '" + plan.status() + "'.");
        }

        String nextText = TextNormalizer.required(cmd.actionText(), "actionText");
        if (plan.status() == ActionPlanStatus.APPROVED && !nextText.equals(existing.actionText())) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Approved action text is locked; only progress, actionTaken, and changeObserved may be updated.");
        }

        ActionItemStatus nextStatus = cmd.status() == null ? existing.status() : cmd.status();
        Instant now = clock.instant();
        Instant completedAt = nextStatus == ActionItemStatus.COMPLETED
                ? (existing.completedAt() != null ? existing.completedAt() : now)
                : null;
        UUID actorId = authorization.currentUserId();

        ActionPlanAction updated = new ActionPlanAction(
                existing.id(),
                existing.actionPlanId(),
                existing.sequenceNo(),
                nextText,
                plan.status() == ActionPlanStatus.APPROVED ? existing.ownerUserId() : cmd.ownerUserId(),
                plan.status() == ActionPlanStatus.APPROVED ? existing.dueDate() : cmd.dueDate(),
                nextStatus,
                TextNormalizer.optional(cmd.actionTaken()),
                TextNormalizer.optional(cmd.changeObserved()),
                completedAt,
                existing.createdAt(),
                now);
        plans.updateAction(updated, actorId);
        audit.recordUpdate(
                "action_plan_actions",
                existing.id(),
                Map.of("status", existing.status().name()),
                Map.of("status", updated.status().name()),
                null);
        return updated;
    }

    @Transactional
    public ActionPlanDetails submit(UUID planId) {
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan existing = plans.findById(institutionId, planId)
                .orElseThrow(() -> new NotFoundException("Action plan", planId));
        authorization.requireCourse(Permission.ACTIONPLAN_SUBMIT, existing.courseId(), existing.departmentId());

        if (!existing.status().isEditable()) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Only DRAFT or REVISION_REQUESTED action plans can be submitted.");
        }

        List<ActionPlanAction> items = plans.findActions(existing.id());
        if (TextNormalizer.optional(existing.observation()) == null && items.isEmpty()) {
            throw new ValidationException(
                    "observation",
                    "Provide an observation or at least one action item before submitting.");
        }

        UUID actorId = authorization.currentUserId();
        ActionPlan submitted = new ActionPlan(
                existing.id(),
                existing.institutionId(),
                existing.departmentId(),
                existing.courseId(),
                existing.academicYearId(),
                existing.semesterId(),
                existing.courseOutcomeId(),
                existing.programOutcomeId(),
                existing.previousPlanId(),
                existing.calculationRunId(),
                existing.title(),
                existing.targetValue(),
                existing.attainedValue(),
                existing.gapValue(),
                existing.observation(),
                ActionPlanStatus.SUBMITTED,
                existing.authorUserId(),
                existing.reviewerUserId(),
                existing.reviewedAt(),
                existing.reviewComments(),
                existing.aiGenerated(),
                existing.sourceMetrics(),
                existing.aiMetadata(),
                existing.createdAt(),
                clock.instant());
        plans.updatePlan(submitted, actorId);
        audit.recordAction(AuditAction.OTHER, "action_plans", existing.id(), "ACTION_PLAN_SUBMITTED");
        return new ActionPlanDetails(submitted, items);
    }

    @Transactional
    public ActionPlanDetails review(UUID planId, ActionPlanReviewDecision decision, String comments) {
        if (decision == null) {
            throw new ValidationException("decision", "decision is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan existing = plans.findById(institutionId, planId)
                .orElseThrow(() -> new NotFoundException("Action plan", planId));
        authorization.requireDepartment(Permission.REVIEW_APPROVE, existing.departmentId());

        if (existing.status() != ActionPlanStatus.SUBMITTED) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Only SUBMITTED action plans can be reviewed.");
        }

        UUID reviewerId = authorization.currentUserId();
        if (reviewerId.equals(existing.authorUserId())) {
            throw new ForbiddenException(
                    ErrorCode.ACTION_PLAN_SELF_REVIEW_FORBIDDEN,
                    "Authors cannot approve or review their own action plan.");
        }

        String trimmedComments = TextNormalizer.optional(comments);
        if (decision == ActionPlanReviewDecision.RETURNED && trimmedComments == null) {
            throw new ValidationException("comments", "Review comments are required when returning an action plan.");
        }

        ActionPlanStatus nextStatus = decision == ActionPlanReviewDecision.APPROVED
                ? ActionPlanStatus.APPROVED
                : ActionPlanStatus.REVISION_REQUESTED;
        Instant now = clock.instant();

        ActionPlan reviewed = new ActionPlan(
                existing.id(),
                existing.institutionId(),
                existing.departmentId(),
                existing.courseId(),
                existing.academicYearId(),
                existing.semesterId(),
                existing.courseOutcomeId(),
                existing.programOutcomeId(),
                existing.previousPlanId(),
                existing.calculationRunId(),
                existing.title(),
                existing.targetValue(),
                existing.attainedValue(),
                existing.gapValue(),
                existing.observation(),
                nextStatus,
                existing.authorUserId(),
                reviewerId,
                now,
                trimmedComments,
                existing.aiGenerated(),
                existing.sourceMetrics(),
                existing.aiMetadata(),
                existing.createdAt(),
                now);
        plans.updatePlan(reviewed, reviewerId);

        AuditAction auditAction = decision == ActionPlanReviewDecision.APPROVED
                ? AuditAction.APPROVE
                : AuditAction.UPDATE;
        audit.record(auditAction, "action_plans", existing.id(),
                auditPayload(existing), auditPayload(reviewed), trimmedComments);

        if (existing.authorUserId() != null) {
            notifications.notifyUser(
                    institutionId,
                    existing.authorUserId(),
                    decision == ActionPlanReviewDecision.APPROVED ? "ACTION_PLAN_APPROVED" : "ACTION_PLAN_RETURNED",
                    decision == ActionPlanReviewDecision.APPROVED
                            ? "Action plan approved: " + existing.title()
                            : "Action plan returned for revision: " + existing.title(),
                    trimmedComments,
                    "action_plans",
                    existing.id(),
                    "action-plan-review-" + existing.id() + "-" + now.toEpochMilli(),
                    reviewerId);
        }

        return new ActionPlanDetails(reviewed, plans.findActions(existing.id()));
    }

    @Transactional
    public ActionPlanDetails close(UUID planId) {
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan existing = loadWritablePlan(institutionId, planId);
        if (existing.status() != ActionPlanStatus.APPROVED) {
            throw new ConflictException(
                    ErrorCode.ACTION_PLAN_STATE_INVALID,
                    "Only APPROVED action plans can be closed.");
        }
        UUID actorId = authorization.currentUserId();
        ActionPlan closed = new ActionPlan(
                existing.id(),
                existing.institutionId(),
                existing.departmentId(),
                existing.courseId(),
                existing.academicYearId(),
                existing.semesterId(),
                existing.courseOutcomeId(),
                existing.programOutcomeId(),
                existing.previousPlanId(),
                existing.calculationRunId(),
                existing.title(),
                existing.targetValue(),
                existing.attainedValue(),
                existing.gapValue(),
                existing.observation(),
                ActionPlanStatus.CLOSED,
                existing.authorUserId(),
                existing.reviewerUserId(),
                existing.reviewedAt(),
                existing.reviewComments(),
                existing.aiGenerated(),
                existing.sourceMetrics(),
                existing.aiMetadata(),
                existing.createdAt(),
                clock.instant());
        plans.updatePlan(closed, actorId);
        audit.recordAction(AuditAction.UPDATE, "action_plans", existing.id(), "ACTION_PLAN_CLOSED");
        return new ActionPlanDetails(closed, plans.findActions(existing.id()));
    }

    private ActionPlan loadReadable(UUID planId) {
        if (planId == null) {
            throw new ValidationException("planId", "planId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        ActionPlan plan = plans.findById(institutionId, planId)
                .orElseThrow(() -> new NotFoundException("Action plan", planId));
        authorization.requireAny(
                Permission.ACTIONPLAN_READ,
                AccessContext.course(plan.courseId(), plan.departmentId()),
                Permission.ACTIONPLAN_READ_DEPARTMENT,
                AccessContext.department(plan.departmentId()));
        return plan;
    }

    private ActionPlan loadWritablePlan(UUID institutionId, UUID planId) {
        if (planId == null) {
            throw new ValidationException("planId", "planId is required.");
        }
        ActionPlan plan = plans.findById(institutionId, planId)
                .orElseThrow(() -> new NotFoundException("Action plan", planId));
        authorization.requireCourse(Permission.ACTIONPLAN_WRITE, plan.courseId(), plan.departmentId());
        return plan;
    }

    private void validateReferences(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID courseOutcomeId,
            UUID previousPlanId,
            UUID currentPlanId) {
        if (academicYearId == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("Academic year", academicYearId));
        if (semesterId != null) {
            var sem = semesters.findById(institutionId, semesterId)
                    .orElseThrow(() -> new NotFoundException("Semester", semesterId));
            if (!academicYearId.equals(sem.academicYearId())) {
                throw new ValidationException("semesterId", "Semester does not belong to the academic year.");
            }
        }
        if (courseOutcomeId != null) {
            CourseOutcome co = courseOutcomes.findById(institutionId, courseOutcomeId)
                    .orElseThrow(() -> new NotFoundException("Course outcome", courseOutcomeId));
            if (!courseId.equals(co.courseId())) {
                throw new ValidationException("courseOutcomeId", "Course outcome does not belong to this course.");
            }
        }
        if (previousPlanId != null) {
            if (previousPlanId.equals(currentPlanId)) {
                throw new ValidationException("previousPlanId", "previousPlanId cannot reference the same plan.");
            }
            plans.findById(institutionId, previousPlanId)
                    .orElseThrow(() -> new NotFoundException("Previous action plan", previousPlanId));
        }
    }

    private void validateAiDraftInvariant(boolean aiGenerated, Map<String, Object> aiMetadata) {
        if (aiGenerated && (aiMetadata == null || aiMetadata.isEmpty())) {
            throw new ValidationException(
                    "aiMetadata",
                    "aiMetadata is required when aiGenerated is true; AI drafts cannot be auto-approved.");
        }
    }

    private BigDecimal computeGap(BigDecimal targetValue, BigDecimal attainedValue) {
        if (targetValue == null || attainedValue == null) {
            return null;
        }
        return targetValue.subtract(attainedValue);
    }

    private Map<String, Object> auditPayload(ActionPlan plan) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", plan.status().name());
        payload.put("title", plan.title());
        payload.put("courseId", plan.courseId() == null ? null : plan.courseId().toString());
        payload.put("aiGenerated", plan.aiGenerated());
        return payload;
    }

    public record ActionPlanDetails(ActionPlan plan, List<ActionPlanAction> actions) {
    }

    public record CreatePlanCommand(
            UUID academicYearId,
            UUID semesterId,
            UUID courseOutcomeId,
            UUID programOutcomeId,
            UUID previousPlanId,
            UUID calculationRunId,
            String title,
            BigDecimal targetValue,
            BigDecimal attainedValue,
            String observation,
            boolean aiGenerated,
            Map<String, Object> sourceMetrics,
            Map<String, Object> aiMetadata) {
    }

    public record UpdatePlanCommand(
            UUID semesterId,
            UUID courseOutcomeId,
            UUID programOutcomeId,
            UUID previousPlanId,
            UUID calculationRunId,
            String title,
            BigDecimal targetValue,
            BigDecimal attainedValue,
            String observation,
            boolean aiGenerated,
            Map<String, Object> sourceMetrics,
            Map<String, Object> aiMetadata) {
    }

    public record AddActionCommand(
            int sequenceNo,
            String actionText,
            UUID ownerUserId,
            LocalDate dueDate,
            ActionItemStatus status,
            String actionTaken,
            String changeObserved) {
    }

    public record UpdateActionCommand(
            String actionText,
            UUID ownerUserId,
            LocalDate dueDate,
            ActionItemStatus status,
            String actionTaken,
            String changeObserved) {
    }
}
