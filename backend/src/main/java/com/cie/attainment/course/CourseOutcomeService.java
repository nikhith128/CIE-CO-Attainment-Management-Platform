package com.cie.attainment.course;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course outcome (CO) setup and reordering.
 *
 * <p>CO counts are strictly configurable ({@code 1..20}) with no hard-coded default of 5 or 6
 * (OQ-03). Reorder executes collision-free updates within {@code ck_course_outcomes_number}
 * ({@code 1..20}) and {@code uq_course_outcomes_number} / {@code uq_course_outcomes_code}.</p>
 */
@Service
public class CourseOutcomeService {

    static final String ENTITY = "course_outcomes";
    static final int MIN_CO_NUMBER = 1;
    static final int MAX_CO_NUMBER = 20;
    private static final int MAX_CO_CODE_LENGTH = 20;
    private static final int MAX_STATEMENT_LENGTH = 2000;
    private static final BigDecimal MAX_TARGET = new BigDecimal("100.00");

    public record ReorderCommand(UUID id, int coNumber, String coCode) {
    }

    private final CourseOutcomeRepository outcomes;
    private final CourseRepository courses;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public CourseOutcomeService(
            CourseOutcomeRepository outcomes,
            CourseRepository courses,
            AuthorizationService authorization,
            AuditService audit) {
        this.outcomes = outcomes;
        this.courses = courses;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<CourseOutcome> list(UUID courseId, Pageable pageable) {
        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireAnyCourseRead(course.id(), course.departmentId());

        return outcomes.findPage(institutionId, courseId, pageable);
    }

    @Transactional
    public CourseOutcome create(
            UUID courseId,
            String coCode,
            Integer coNumber,
            String statement,
            BigDecimal targetValue) {

        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.COURSE_UPDATE, course.id(), course.departmentId());

        String normalizedCode = normalizeCoCode(coCode, "coCode");
        String normalizedStatement = normalizeStatement(statement);
        validateTargetValue(targetValue);

        int resolvedNumber;
        if (coNumber == null) {
            resolvedNumber = outcomes.maxCoNumber(courseId) + 1;
            if (resolvedNumber > MAX_CO_NUMBER) {
                throw new ValidationException(
                        "coNumber",
                        "A course may have at most " + MAX_CO_NUMBER + " course outcomes.");
            }
        } else {
            validateCoNumber(coNumber);
            resolvedNumber = coNumber;
        }

        if (outcomes.existsByCode(courseId, normalizedCode)) {
            throw new ConflictException(
                    "Course outcome code '" + normalizedCode + "' already exists for this course.");
        }
        if (outcomes.existsByNumber(courseId, resolvedNumber)) {
            throw new ConflictException(
                    "Course outcome number " + resolvedNumber + " already exists for this course.");
        }

        CourseOutcome outcome = new CourseOutcome(
                UUID.randomUUID(),
                courseId,
                resolvedNumber,
                normalizedCode,
                normalizedStatement,
                targetValue,
                null,
                null);
        try {
            outcomes.insert(outcome, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException(
                    "Course outcome code or number already exists for this course.");
        }

        CourseOutcome saved = outcomes.findById(institutionId, outcome.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted course outcome could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public List<CourseOutcome> reorder(UUID courseId, List<ReorderCommand> items) {
        if (courseId == null) {
            throw new ValidationException("courseId", "courseId is required.");
        }
        if (items == null || items.isEmpty()) {
            throw new ValidationException("items", "items must not be empty.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.COURSE_UPDATE, course.id(), course.departmentId());

        List<CourseOutcome> existing = outcomes.findAllByCourse(institutionId, courseId);
        if (existing.isEmpty()) {
            throw new ValidationException(
                    "items", "Course has no active course outcomes to reorder.");
        }

        Map<UUID, CourseOutcome> byId = existing.stream()
                .collect(Collectors.toMap(CourseOutcome::id, Function.identity()));

        Set<UUID> seenIds = new HashSet<>();
        Set<Integer> seenNumbers = new HashSet<>();
        Set<String> seenCodes = new HashSet<>();
        Map<UUID, ReorderTarget> targetsById = new LinkedHashMap<>();

        for (ReorderCommand item : items) {
            if (item == null || item.id() == null) {
                throw new ValidationException("items", "Each item must specify an id.");
            }
            if (!seenIds.add(item.id())) {
                throw new ValidationException(
                        "items", "Duplicate course outcome id in reorder payload.");
            }
            CourseOutcome current = byId.get(item.id());
            if (current == null) {
                throw new NotFoundException("Course outcome", item.id());
            }

            validateCoNumber(item.coNumber());
            if (!seenNumbers.add(item.coNumber())) {
                throw new ValidationException(
                        "items", "Duplicate coNumber " + item.coNumber() + " in reorder payload.");
            }

            String resolvedCode = item.coCode() == null
                    ? current.coCode()
                    : normalizeCoCode(item.coCode(), "coCode");
            if (!seenCodes.add(resolvedCode)) {
                throw new ValidationException(
                        "items", "Duplicate coCode '" + resolvedCode + "' in reorder payload.");
            }

            targetsById.put(item.id(), new ReorderTarget(item.coNumber(), resolvedCode));
        }

        if (targetsById.size() != existing.size()) {
            throw new ValidationException(
                    "items", "All active course outcomes for the course must be included.");
        }

        applyCollisionFreeReorder(existing, targetsById, actorId);

        List<CourseOutcome> updated = outcomes.findAllByCourse(institutionId, courseId);
        Map<UUID, CourseOutcome> updatedById = updated.stream()
                .collect(Collectors.toMap(CourseOutcome::id, Function.identity()));
        for (CourseOutcome before : existing) {
            CourseOutcome after = updatedById.get(before.id());
            if (after != null
                    && (before.coNumber() != after.coNumber()
                            || !before.coCode().equals(after.coCode()))) {
                audit.recordUpdate(
                        ENTITY, before.id(), snapshot(before), snapshot(after), "REORDER");
            }
        }
        return updated;
    }

    private void applyCollisionFreeReorder(
            List<CourseOutcome> existing,
            Map<UUID, ReorderTarget> targetsById,
            UUID actorId) {

        // Phase 1: move any changing co_code through a temporary unique token so swapping codes
        // (for example CO1 <-> CO2) never collides with uq_course_outcomes_code.
        List<CourseOutcome> codeChanges = existing.stream()
                .filter(co -> !co.coCode().equals(targetsById.get(co.id()).coCode()))
                .toList();
        for (CourseOutcome co : codeChanges) {
            outcomes.updateCodeOnly(co.id(), "__TMP_" + co.id(), actorId);
        }

        // Phase 2: move co_number values without leaving [1..20] or colliding on
        // uq_course_outcomes_number.
        Map<UUID, Integer> currentNumbers = new HashMap<>();
        for (CourseOutcome co : existing) {
            currentNumbers.put(co.id(), co.coNumber());
        }

        Integer freeSlot = findFreeSlot(currentNumbers.values());

        while (true) {
            List<UUID> pending = existing.stream()
                    .map(CourseOutcome::id)
                    .filter(id -> !currentNumbers.get(id).equals(targetsById.get(id).coNumber()))
                    .toList();
            if (pending.isEmpty()) {
                break;
            }

            Set<Integer> occupied = new HashSet<>(currentNumbers.values());
            UUID directMove = null;
            for (UUID id : pending) {
                int targetNumber = targetsById.get(id).coNumber();
                if (!occupied.contains(targetNumber)) {
                    directMove = id;
                    break;
                }
            }

            if (directMove != null) {
                int targetNumber = targetsById.get(directMove).coNumber();
                outcomes.updateNumberOnly(directMove, targetNumber, actorId);
                currentNumbers.put(directMove, targetNumber);
                continue;
            }

            // Every pending item is part of a permutation cycle; park one item in the free slot
            // to break the cycle while staying inside ck_course_outcomes_number (1..20).
            if (freeSlot == null) {
                throw new ConflictException(
                        "Cannot swap course outcome numbers in-place when all 20 slots are occupied.");
            }
            UUID cycleBreaker = pending.get(0);
            outcomes.updateNumberOnly(cycleBreaker, freeSlot, actorId);
            currentNumbers.put(cycleBreaker, freeSlot);
            freeSlot = null;
        }

        // Phase 3: write final co_code values now that temporary tokens cleared collisions.
        for (CourseOutcome co : codeChanges) {
            outcomes.updateCodeOnly(co.id(), targetsById.get(co.id()).coCode(), actorId);
        }
    }

    private static Integer findFreeSlot(Iterable<Integer> used) {
        Set<Integer> usedSet = new HashSet<>();
        for (Integer number : used) {
            usedSet.add(number);
        }
        for (int candidate = MAX_CO_NUMBER; candidate >= MIN_CO_NUMBER; candidate--) {
            if (!usedSet.contains(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String normalizeCoCode(String code, String field) {
        String normalized = TextNormalizer.code(code, field);
        if (normalized.length() > MAX_CO_CODE_LENGTH) {
            throw new ValidationException(
                    field, field + " must be at most " + MAX_CO_CODE_LENGTH + " characters.");
        }
        return normalized;
    }

    private static String normalizeStatement(String statement) {
        String normalized = TextNormalizer.required(statement, "statement");
        if (normalized.length() > MAX_STATEMENT_LENGTH) {
            throw new ValidationException(
                    "statement", "statement must be at most " + MAX_STATEMENT_LENGTH + " characters.");
        }
        return normalized;
    }

    private static void validateCoNumber(int coNumber) {
        if (coNumber < MIN_CO_NUMBER || coNumber > MAX_CO_NUMBER) {
            throw new ValidationException(
                    "coNumber",
                    "coNumber must be between " + MIN_CO_NUMBER + " and " + MAX_CO_NUMBER + ".");
        }
    }

    private static void validateTargetValue(BigDecimal targetValue) {
        if (targetValue != null
                && (targetValue.signum() < 0 || targetValue.compareTo(MAX_TARGET) > 0)) {
            throw new ValidationException(
                    "targetValue", "targetValue must be between 0.00 and 100.00.");
        }
    }

    private static Map<String, Object> snapshot(CourseOutcome outcome) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", outcome.id());
        values.put("courseId", outcome.courseId());
        values.put("coNumber", outcome.coNumber());
        values.put("coCode", outcome.coCode());
        values.put("statement", outcome.statement());
        values.put("targetValue", outcome.targetValue());
        return values;
    }

    private record ReorderTarget(int coNumber, String coCode) {
    }
}
