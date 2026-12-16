package com.cie.attainment.calculation;

import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.calculation.engine.CalculationEngine;
import com.cie.attainment.calculation.engine.CalculationException;
import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationPolicy;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationResult;
import com.cie.attainment.calculation.engine.DefaultCalculationEngine;
import com.cie.attainment.calculation.engine.InputHashCalculator;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalculationTriggerService {

    private final CourseRepository courses;
    private final AuthorizationService authorization;
    private final CalculationPolicyRepository policies;
    private final CalculationRunRepository runs;
    private final CalculationResultRepository results;
    private final CalculationInputLoader inputLoader;
    private final AuditService audit;
    private final CalculationEngine engine = new DefaultCalculationEngine();

    public CalculationTriggerService(
            CourseRepository courses,
            AuthorizationService authorization,
            CalculationPolicyRepository policies,
            CalculationRunRepository runs,
            CalculationResultRepository results,
            CalculationInputLoader inputLoader,
            AuditService audit) {
        this.courses = courses;
        this.authorization = authorization;
        this.policies = policies;
        this.runs = runs;
        this.results = results;
        this.inputLoader = inputLoader;
        this.audit = audit;
    }

    @Transactional
    public CalculationRun trigger(UUID courseId, CalculationTriggerReason reason) {
        if (courseId == null) {
            throw new NotFoundException("Course", null);
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.CALCULATION_RUN, course.id(), course.departmentId());

        if (runs.existsActiveRun(course.id())) {
            throw new ConflictException(
                    ErrorCode.CALCULATION_ALREADY_RUNNING,
                    "A calculation run is already active for this course.");
        }

        CalculationPolicyVersion policyVersion = policies.findEffectiveApproved(institutionId, LocalDate.now())
                .orElseThrow(() -> new ConflictException(
                        "No approved effective calculation policy exists for this institution. "
                                + "Approve/activate a policy before running calculations."));

        CourseContext context = results.findCourseContext(course.id())
                .orElseThrow(() -> new NotFoundException("Course context", course.id()));
        if (context.academicYearId() == null || context.semesterId() == null) {
            throw new ConflictException(
                    "Course is missing current academic-year/semester context required for a calculation run.");
        }

        CalculationInput input = inputLoader.load(course.id(), institutionId);
        CalculationPolicy enginePolicy = toEnginePolicy(policyVersion);
        String inputHash = InputHashCalculator.compute(input, enginePolicy);
        UUID supersedesRunId = runs.findCurrentOrLatestUsable(course.id())
                .map(CalculationRun::id)
                .orElse(null);

        UUID actorId = authorization.currentUserId();
        UUID runId = UUID.randomUUID();
        Instant now = Instant.now();
        CalculationRun queued = new CalculationRun(
                runId, course.id(), policyVersion.id(), CalculationRunType.FULL,
                CalculationRunStatus.QUEUED, false, inputHash, supersedesRunId, actorId,
                reason == null ? CalculationTriggerReason.MANUAL : reason,
                input.students().size(), null, null, now, null, Map.of("stage", "QUEUED"), now, now);
        runs.insertQueued(queued, actorId);
        runs.markRunning(runId, now, actorId);

        try {
            CalculationResult calc = engine.calculate(input, enginePolicy);

            List<StudentCoResultRecord> studentRows = new ArrayList<>();
            for (CalculationResult.StudentCoResult r : calc.studentCoResults()) {
                studentRows.add(new StudentCoResultRecord(
                        UUID.randomUUID(), runId, policyVersion.id(), r.studentId(), course.id(), r.courseOutcomeId(),
                        context.academicYearId(), context.semesterId(),
                        r.earnedMarks(), r.maxMarks(), r.percentageExact(), r.percentage(),
                        r.mappedQuestionCount(), r.explanation(), now, now));
            }

            List<CourseCoAttainmentRecord> coRows = new ArrayList<>();
            for (CalculationResult.CourseCoAttainmentResult r : calc.coAttainments()) {
                coRows.add(new CourseCoAttainmentRecord(
                        UUID.randomUUID(), runId, policyVersion.id(), course.id(), r.courseOutcomeId(),
                        context.academicYearId(), context.semesterId(), r.coNumber(), r.coCode(),
                        r.targetPercent(), r.formativePercent(), r.formativeLevel(),
                        r.summativePercent(), r.summativeLevel(), r.directValue(),
                        r.indirectPercent(), r.indirectLevel(), r.finalValue(),
                        r.studentsCounted(), r.studentsMeetingTarget(), r.gapValue(), r.calculationTrace(), now, now));
            }

            results.insertStudentCoResults(studentRows);
            results.insertCourseCoAttainments(coRows);
            runs.supersedeCurrentSucceeded(course.id(), actorId);

            Map<String, Object> trace = new LinkedHashMap<>(calc.runTrace());
            trace.put("inputHash", calc.inputHash());
            trace.put("persistedStudentCoRows", studentRows.size());
            trace.put("persistedCourseCoRows", coRows.size());
            runs.markSucceeded(runId, Instant.now(), trace, actorId);

            audit.record(
                    AuditAction.OTHER,
                    "calculation_runs",
                    runId,
                    null,
                    Map.of(
                            "courseId", course.id().toString(),
                            "policyVersionId", policyVersion.id().toString(),
                            "inputHash", calc.inputHash(),
                            "studentCount", input.students().size(),
                            "coCount", coRows.size()),
                    "CALCULATION_RUN_SUCCEEDED");

            return runs.findById(course.id(), runId)
                    .orElseThrow(() -> new IllegalStateException("Calculation run missing after completion"));
        } catch (CalculationException ex) {
            runs.markFailed(runId, ex.errorCode().name(), ex.getMessage(), Instant.now(), actorId);
            throw new ValidationException(ex.errorCode().name().toLowerCase(), ex.getMessage());
        } catch (RuntimeException ex) {
            runs.markFailed(runId, "CALCULATION_FAILED", ex.getMessage(), Instant.now(), actorId);
            throw ex;
        }
    }

    private CalculationPolicy toEnginePolicy(CalculationPolicyVersion v) {
        if (v.status() != PolicyStatus.APPROVED) {
            throw new ConflictException("Calculation policy must be APPROVED before use.");
        }
        return new CalculationPolicy(
                v.id(), "v" + v.versionNo(),
                v.formativeWeight(), v.summativeWeight(), v.directWeight(), v.indirectWeight(),
                v.targetStudentScorePct(), v.thresholdLevel1(), v.thresholdLevel2(), v.thresholdLevel3(),
                v.roundingDecimals(), toRoundingMode(v.roundingMode()),
                toInclusion(v.missingMarkRule()), toInclusion(v.absentMarkRule()), toInclusion(v.withheldMarkRule()),
                toInclusion(v.exemptMarkRule()),
                new CalculationPolicy.SummativeSourceConfig("SEE", "SEE", new BigDecimal("100"), true),
                CoAverageBlankRuleType.EXCLUDE_BLANK,
                true,
                null);
    }

    private RoundingMode toRoundingMode(PolicyRoundingMode mode) {
        if (mode == null) return RoundingMode.UP;
        return switch (mode) {
            case ROUNDUP -> RoundingMode.UP;
            case ROUND_HALF_UP -> RoundingMode.HALF_UP;
            case ROUND_HALF_EVEN -> RoundingMode.HALF_EVEN;
            case TRUNCATE -> RoundingMode.DOWN;
        };
    }

    private MarkInclusionRuleType toInclusion(MarkInclusionRule rule) {
        if (rule == null) return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
        if (rule == MarkInclusionRule.COUNT_AS_ZERO) {
            return MarkInclusionRuleType.COUNT_AS_ZERO;
        }
        return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
    }
}


