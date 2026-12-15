package com.cie.attainment.course;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages the versioned CO-to-PO/PSO mapping matrix for a course ({@code FR-COMAP-001..006}).
 */
@Service
public class CoPoMappingService {

    public record CoPoMappingCommand(
            UUID courseOutcomeId,
            UUID programOutcomeId,
            UUID programSpecificOutcomeId,
            int strength,
            String changeReason) {
    }

    public record CoPoMatrixView(
            UUID courseId,
            List<CourseOutcome> courseOutcomes,
            List<ProgramOutcome> programOutcomes,
            List<ProgramSpecificOutcome> programSpecificOutcomes,
            List<CoPoMapping> mappings,
            List<CoPoMapping> history,
            boolean calculationStale) {
    }

    private final CoPoMappingRepository mappings;
    private final CourseRepository courses;
    private final CourseOutcomeRepository courseOutcomes;
    private final ProgramOutcomeRepository programOutcomes;
    private final ProgramSpecificOutcomeRepository programSpecificOutcomes;
    private final CalculationStalenessRepository staleness;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public CoPoMappingService(
            CoPoMappingRepository mappings,
            CourseRepository courses,
            CourseOutcomeRepository courseOutcomes,
            ProgramOutcomeRepository programOutcomes,
            ProgramSpecificOutcomeRepository programSpecificOutcomes,
            CalculationStalenessRepository staleness,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.mappings = mappings;
        this.courses = courses;
        this.courseOutcomes = courseOutcomes;
        this.programOutcomes = programOutcomes;
        this.programSpecificOutcomes = programSpecificOutcomes;
        this.staleness = staleness;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CoPoMatrixView getMatrix(UUID courseId, boolean includeHistory) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.MAPPING_READ, course.id(), course.departmentId());

        List<CourseOutcome> cos = courseOutcomes.findAllByCourse(institutionId, courseId);
        List<ProgramOutcome> pos =
                programOutcomes.findPage(institutionId, PageRequest.of(0, 200)).getContent();
        List<ProgramSpecificOutcome> psos =
                programSpecificOutcomes
                        .findPage(institutionId, course.departmentId(), PageRequest.of(0, 200))
                        .getContent();
        List<CoPoMapping> active = mappings.findActiveByCourse(institutionId, courseId);
        List<CoPoMapping> history =
                includeHistory ? mappings.findHistoryByCourse(institutionId, courseId) : List.of();
        return new CoPoMatrixView(courseId, cos, pos, psos, active, history, false);
    }

    @Transactional
    public CoPoMatrixView saveMatrix(UUID courseId, List<CoPoMappingCommand> commands) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.MAPPING_WRITE, course.id(), course.departmentId());

        Map<UUID, CourseOutcome> coById = courseOutcomes.findAllByCourse(institutionId, courseId)
                .stream()
                .collect(Collectors.toMap(CourseOutcome::id, Function.identity()));
        Map<UUID, ProgramOutcome> poById =
                programOutcomes.findPage(institutionId, PageRequest.of(0, 200)).getContent().stream()
                        .collect(Collectors.toMap(ProgramOutcome::id, Function.identity()));
        Map<UUID, ProgramSpecificOutcome> psoById =
                programSpecificOutcomes
                        .findPage(institutionId, course.departmentId(), PageRequest.of(0, 200))
                        .getContent()
                        .stream()
                        .collect(Collectors.toMap(ProgramSpecificOutcome::id, Function.identity()));

        Set<String> seenPairs = new HashSet<>();
        for (CoPoMappingCommand cmd : commands) {
            if (cmd.strength() < 0 || cmd.strength() > 3) {
                throw new ApiException(
                        ErrorCode.MAPPING_INVALID_STRENGTH,
                        "CO-to-PO/PSO mapping strength must be between 0 and 3.");
            }
            if ((cmd.programOutcomeId() == null) == (cmd.programSpecificOutcomeId() == null)) {
                throw new ValidationException(
                        "mappings",
                        "Each mapping must specify exactly one of programOutcomeId or programSpecificOutcomeId.");
            }
            if (!coById.containsKey(cmd.courseOutcomeId())) {
                throw new NotFoundException("CourseOutcome", cmd.courseOutcomeId());
            }
            if (cmd.programOutcomeId() != null && !poById.containsKey(cmd.programOutcomeId())) {
                throw new NotFoundException("ProgramOutcome", cmd.programOutcomeId());
            }
            if (cmd.programSpecificOutcomeId() != null
                    && !psoById.containsKey(cmd.programSpecificOutcomeId())) {
                throw new NotFoundException(
                        "ProgramSpecificOutcome", cmd.programSpecificOutcomeId());
            }
            UUID targetId = cmd.programOutcomeId() != null
                    ? cmd.programOutcomeId()
                    : cmd.programSpecificOutcomeId();
            if (!seenPairs.add(cmd.courseOutcomeId() + ":" + targetId)) {
                throw new ValidationException(
                        "mappings", "Duplicate CO-to-PO/PSO target entry in request.");
            }
        }

        List<CoPoMapping> current = mappings.findActiveByCourse(institutionId, courseId);
        Map<String, CoPoMapping> currentByPair = new HashMap<>();
        for (CoPoMapping row : current) {
            UUID targetId = row.programOutcomeId() != null
                    ? row.programOutcomeId()
                    : row.programSpecificOutcomeId();
            currentByPair.put(row.courseOutcomeId() + ":" + targetId, row);
        }

        Instant now = Instant.now(clock);
        Set<String> keptPairs = new HashSet<>();
        List<CoPoMapping> activeAfter = new ArrayList<>();

        for (CoPoMappingCommand cmd : commands) {
            UUID targetId = cmd.programOutcomeId() != null
                    ? cmd.programOutcomeId()
                    : cmd.programSpecificOutcomeId();
            String pairKey = cmd.courseOutcomeId() + ":" + targetId;
            keptPairs.add(pairKey);

            CoPoMapping existing = currentByPair.get(pairKey);
            if (existing != null && existing.strength() == cmd.strength()) {
                activeAfter.add(existing);
                continue;
            }
            if (existing != null) {
                mappings.closeMapping(existing.id(), now, actorId);
            }
            int nextVersion = existing != null
                    ? existing.versionNo() + 1
                    : mappings.maxVersionNo(cmd.courseOutcomeId(), targetId) + 1;

            CourseOutcome co = coById.get(cmd.courseOutcomeId());
            ProgramOutcome po = cmd.programOutcomeId() == null
                    ? null
                    : poById.get(cmd.programOutcomeId());
            ProgramSpecificOutcome pso = cmd.programSpecificOutcomeId() == null
                    ? null
                    : psoById.get(cmd.programSpecificOutcomeId());

            CoPoMapping inserted = new CoPoMapping(
                    UUID.randomUUID(),
                    cmd.courseOutcomeId(),
                    co.coCode(),
                    cmd.programOutcomeId(),
                    po == null ? null : po.code(),
                    cmd.programSpecificOutcomeId(),
                    pso == null ? null : pso.code(),
                    cmd.strength(),
                    nextVersion,
                    existing == null ? null : existing.id(),
                    now,
                    null,
                    cmd.changeReason() == null || cmd.changeReason().isBlank()
                            ? null
                            : cmd.changeReason().strip(),
                    now,
                    now);
            mappings.insert(inserted, actorId);
            activeAfter.add(inserted);
        }

        for (Map.Entry<String, CoPoMapping> entry : currentByPair.entrySet()) {
            if (!keptPairs.contains(entry.getKey())) {
                mappings.closeMapping(entry.getValue().id(), now, actorId);
            }
        }

        int staleCount = staleness.markCourseRunsStale(courseId, actorId);
        audit.recordUpdate(
                "co_po_mappings",
                courseId,
                Map.of("activeCount", current.size()),
                Map.of("activeCount", activeAfter.size()),
                "CO_PO_MATRIX_UPDATED");

        return new CoPoMatrixView(
                courseId,
                new ArrayList<>(coById.values()),
                new ArrayList<>(poById.values()),
                new ArrayList<>(psoById.values()),
                activeAfter,
                List.of(),
                staleCount > 0);
    }
}
