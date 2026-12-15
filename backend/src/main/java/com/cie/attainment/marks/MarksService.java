package com.cie.attainment.marks;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.audit.AuditAction;
import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ApiException;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.CalculationStalenessRepository;
import com.cie.attainment.student.CourseEnrollment;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
 * Marks read, bulk save (`PUT`), partial save (`PATCH`), and import persistence
 * ({@code FR-MARKS-001..011}).
 */
@Service
public class MarksService {

    public record MarkCellCommand(
            UUID studentId,
            UUID questionId,
            BigDecimal obtainedMarks,
            MarkStatus status,
            EntrySource entrySource,
            String remarks) {
    }

    public record SaveMarksCommand(Long version, List<MarkCellCommand> marks) {
    }

    public record EnrolledStudentHeader(UUID studentId, String usn, String fullName) {
    }

    public record MarksGrid(
            UUID assessmentId,
            UUID courseId,
            AssessmentStatus assessmentStatus,
            long version,
            List<EnrolledStudentHeader> students,
            List<AssessmentQuestion> questions,
            List<StudentMark> marks) {
    }

    public record SaveMarksResult(
            UUID assessmentId,
            int saved,
            long version,
            boolean calculationStale) {
    }

    private final StudentMarkRepository studentMarks;
    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final EnrollmentRepository enrollments;
    private final CalculationStalenessRepository staleness;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final Clock clock;

    public MarksService(
            StudentMarkRepository studentMarks,
            AssessmentRepository assessments,
            AssessmentQuestionRepository questions,
            EnrollmentRepository enrollments,
            CalculationStalenessRepository staleness,
            AuthorizationService authorization,
            AuditService audit,
            Clock clock) {
        this.studentMarks = studentMarks;
        this.assessments = assessments;
        this.questions = questions;
        this.enrollments = enrollments;
        this.staleness = staleness;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MarksGrid getMarksGrid(UUID assessmentId) {
        UUID institutionId = authorization.currentInstitutionId();
        Assessment assessment = assessments.findById(institutionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("Assessment", assessmentId));
        authorization.requireCourse(
                Permission.MARKS_READ, assessment.courseId(), assessment.departmentId());

        List<CourseEnrollment> roster = enrollments
                .findCourseRoster(
                        institutionId,
                        assessment.courseId(),
                        assessment.academicYearId(),
                        assessment.semesterId(),
                        assessment.sectionId(),
                        EnrollmentStatus.ACTIVE,
                        PageRequest.of(0, 1000))
                .getContent();

        List<EnrolledStudentHeader> studentHeaders = roster.stream()
                .map(e -> new EnrolledStudentHeader(e.studentId(), e.usn(), e.fullName()))
                .toList();

        List<AssessmentQuestion> questionList = questions.findByAssessmentId(assessmentId);
        List<StudentMark> existingMarks = studentMarks.findByAssessmentId(assessmentId);
        long revision = studentMarks.currentRevision(assessmentId);

        Map<String, StudentMark> cellByKey = new HashMap<>();
        for (StudentMark mark : existingMarks) {
            cellByKey.put(mark.studentId() + ":" + mark.questionId(), mark);
        }

        List<StudentMark> gridCells = new ArrayList<>();
        Instant now = Instant.now(clock);
        for (EnrolledStudentHeader student : studentHeaders) {
            for (AssessmentQuestion q : questionList) {
                StudentMark existing = cellByKey.get(student.studentId() + ":" + q.id());
                if (existing != null) {
                    gridCells.add(existing);
                } else {
                    gridCells.add(new StudentMark(
                            null,
                            student.studentId(),
                            assessmentId,
                            q.id(),
                            null,
                            q.maxMarks(),
                            MarkStatus.NOT_ENTERED,
                            EntrySource.MANUAL,
                            null,
                            null,
                            now,
                            now));
                }
            }
        }

        return new MarksGrid(
                assessmentId,
                assessment.courseId(),
                assessment.status(),
                revision,
                studentHeaders,
                questionList,
                gridCells);
    }

    @Transactional
    public SaveMarksResult saveMarks(
            UUID assessmentId,
            SaveMarksCommand command,
            String ifMatchHeader,
            boolean partialPatch) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();
        Assessment assessment = assessments.findById(institutionId, assessmentId)
                .orElseThrow(() -> new NotFoundException("Assessment", assessmentId));
        authorization.requireCourse(
                Permission.MARKS_WRITE, assessment.courseId(), assessment.departmentId());

        ensureAssessmentMutable(assessment);

        long currentRev = studentMarks.currentRevision(assessmentId);
        Long expectedVersion = resolveExpectedVersion(command.version(), ifMatchHeader);
        if (expectedVersion != null && !expectedVersion.equals(currentRev)) {
            throw new ConflictException(
                    ErrorCode.CONFLICT,
                    "Marks were modified concurrently (expected version "
                            + expectedVersion + ", actual " + currentRev + ").");
        }

        return validateAndPersist(
                institutionId, assessment, command.marks(), null, actorId,
                partialPatch ? "MARKS_PATCHED" : "MARKS_BULK_SAVED");
    }

    @Transactional
    public SaveMarksResult saveImportedMarks(
            UUID institutionId,
            Assessment assessment,
            List<MarkCellCommand> cells,
            UUID importJobId,
            UUID actorId) {
        ensureAssessmentMutable(assessment);
        return validateAndPersist(
                institutionId, assessment, cells, importJobId, actorId, "MARKS_IMPORTED");
    }

    private SaveMarksResult validateAndPersist(
            UUID institutionId,
            Assessment assessment,
            List<MarkCellCommand> cells,
            UUID importJobId,
            UUID actorId,
            String auditReason) {

        Map<UUID, AssessmentQuestion> questionById = questions.findByAssessmentId(assessment.id())
                .stream()
                .collect(Collectors.toMap(AssessmentQuestion::id, Function.identity()));

        Set<UUID> enrolledStudentIds = enrollments
                .findCourseRoster(
                        institutionId,
                        assessment.courseId(),
                        assessment.academicYearId(),
                        assessment.semesterId(),
                        assessment.sectionId(),
                        EnrollmentStatus.ACTIVE,
                        PageRequest.of(0, 2000))
                .getContent()
                .stream()
                .map(CourseEnrollment::studentId)
                .collect(Collectors.toSet());

        Set<String> seenKeys = new HashSet<>();
        Instant now = Instant.now(clock);
        List<StudentMark> validatedMarks = new ArrayList<>(cells.size());

        for (MarkCellCommand cell : cells) {
            if (cell.studentId() == null || cell.questionId() == null) {
                throw new ValidationException("marks", "studentId and questionId are required.");
            }
            String cellKey = cell.studentId() + ":" + cell.questionId();
            if (!seenKeys.add(cellKey)) {
                throw new ApiException(
                        ErrorCode.MARKS_DUPLICATE_CELL,
                        "Duplicate (studentId, questionId) entry in request.");
            }
            if (!enrolledStudentIds.contains(cell.studentId())) {
                throw new ApiException(
                        ErrorCode.ROSTER_UNKNOWN_STUDENT,
                        "Student " + cell.studentId() + " is not enrolled in this offering.");
            }
            AssessmentQuestion question = questionById.get(cell.questionId());
            if (question == null) {
                throw new NotFoundException("AssessmentQuestion", cell.questionId());
            }

            MarkStatus status = cell.status() == null
                    ? (cell.obtainedMarks() != null ? MarkStatus.ENTERED : MarkStatus.NOT_ENTERED)
                    : cell.status();

            BigDecimal normalizedMarks = validateMarkValue(status, cell.obtainedMarks(), question.maxMarks());
            EntrySource source = importJobId != null
                    ? EntrySource.IMPORT
                    : (cell.entrySource() == null ? EntrySource.MANUAL : cell.entrySource());

            validatedMarks.add(new StudentMark(
                    UUID.randomUUID(),
                    cell.studentId(),
                    assessment.id(),
                    question.id(),
                    normalizedMarks,
                    question.maxMarks(),
                    status,
                    source,
                    importJobId,
                    cell.remarks() == null || cell.remarks().isBlank() ? null : cell.remarks().strip(),
                    now,
                    now));
        }

        for (StudentMark mark : validatedMarks) {
            studentMarks.upsert(mark, actorId);
        }

        boolean stale = !validatedMarks.isEmpty()
                && staleness.markCourseRunsStale(assessment.courseId(), actorId) > 0;
        long newRevision = studentMarks.currentRevision(assessment.id());

        audit.record(
                AuditAction.MARKS_UPDATED,
                "student_marks",
                assessment.id(),
                null,
                Map.<String, Object>of(
                        "courseId", assessment.courseId(),
                        "savedCells", validatedMarks.size(),
                        "calculationStale", stale),
                auditReason);

        return new SaveMarksResult(assessment.id(), validatedMarks.size(), newRevision, stale);
    }

    private BigDecimal validateMarkValue(
            MarkStatus status, BigDecimal rawValue, BigDecimal maxMarks) {
        if (status == MarkStatus.ENTERED) {
            if (rawValue == null) {
                throw new ApiException(
                        ErrorCode.MARKS_INVALID_STATUS,
                        "Mark status ENTERED requires a numeric obtainedMarks value.");
            }
            if (rawValue.compareTo(BigDecimal.ZERO) < 0) {
                throw new ApiException(
                        ErrorCode.MARKS_NEGATIVE,
                        "Obtained marks cannot be negative.");
            }
            if (rawValue.compareTo(maxMarks) > 0) {
                throw new ApiException(
                        ErrorCode.MARKS_EXCEEDS_MAX,
                        "Obtained marks (" + rawValue + ") exceed question maxMarks (" + maxMarks + ").");
            }
            if (rawValue.stripTrailingZeros().scale() > 2) {
                throw new ValidationException(
                        "obtainedMarks", "Obtained marks support at most 2 decimal places.");
            }
            return rawValue.setScale(2, RoundingMode.UNNECESSARY);
        }

        if (rawValue != null) {
            throw new ApiException(
                    ErrorCode.MARKS_INVALID_STATUS,
                    "Mark status " + status + " requires obtainedMarks to be null.");
        }
        return null;
    }

    private void ensureAssessmentMutable(Assessment assessment) {
        if (assessment.status() == AssessmentStatus.LOCKED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_LOCKED,
                    "Assessment is locked; unlock with an authorised reason before editing marks.");
        }
        if (assessment.status() == AssessmentStatus.ARCHIVED) {
            throw new ConflictException(
                    ErrorCode.ASSESSMENT_NOT_EDITABLE,
                    "Archived assessments cannot accept mark updates.");
        }
    }

    private Long resolveExpectedVersion(Long bodyVersion, String ifMatchHeader) {
        if (bodyVersion != null) {
            return bodyVersion;
        }
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            return null;
        }
        String stripped = ifMatchHeader.strip().replace("\"", "");
        if ("*".equals(stripped)) {
            return null;
        }
        try {
            return Long.parseLong(stripped);
        } catch (NumberFormatException ex) {
            throw new ValidationException("If-Match", "Invalid If-Match revision header.");
        }
    }
}
