package com.cie.attainment.student;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.institution.SemesterRepository;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Student master maintenance (FR-STU-001, FR-STU-002, FR-STU-005, FR-STU-006).
 *
 * <p>Students are keyed by normalized USN within the caller's institution; matching never uses row
 * position or name.</p>
 */
@Service
public class StudentService {

    static final String ENTITY = "students";
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_EMAIL_LENGTH = 254;

    private final StudentRepository students;
    private final DepartmentRepository departments;
    private final SemesterRepository semesters;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public StudentService(
            StudentRepository students,
            DepartmentRepository departments,
            SemesterRepository semesters,
            AuthorizationService authorization,
            AuditService audit) {
        this.students = students;
        this.departments = departments;
        this.semesters = semesters;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Student> list(
            String search, UUID departmentId, StudentStatus status, Pageable pageable) {

        authorization.require(Permission.STUDENT_READ);
        UUID institutionId = authorization.currentInstitutionId();
        if (departmentId != null) {
            departments.findById(institutionId, departmentId)
                    .orElseThrow(() -> new NotFoundException("Department", departmentId));
        }
        return students.findPage(institutionId, search, departmentId, status, pageable);
    }

    @Transactional(readOnly = true)
    public Student get(UUID studentId) {
        authorization.require(Permission.STUDENT_READ);
        if (studentId == null) {
            throw new ValidationException("studentId", "studentId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        return students.findById(institutionId, studentId)
                .orElseThrow(() -> new NotFoundException("Student", studentId));
    }

    @Transactional
    public Student create(
            UUID departmentId,
            String usn,
            String fullName,
            String email,
            Integer admissionYear,
            UUID currentSemesterId,
            StudentStatus status) {

        authorization.requireInstitution(Permission.STUDENT_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        if (departmentId == null) {
            throw new ValidationException("departmentId", "departmentId is required.");
        }
        departments.findById(institutionId, departmentId)
                .orElseThrow(() -> new NotFoundException("Department", departmentId));

        if (currentSemesterId != null) {
            semesters.findById(institutionId, currentSemesterId)
                    .orElseThrow(() -> new NotFoundException("Semester", currentSemesterId));
        }

        String normalizedUsn = UsnNormalizer.normalize(usn, "usn");
        String normalizedName = normalizeName(fullName);
        String normalizedEmail = normalizeOptionalEmail(email);
        validateAdmissionYear(admissionYear);
        StudentStatus resolvedStatus = status == null ? StudentStatus.ACTIVE : status;

        if (students.existsByUsn(institutionId, normalizedUsn)) {
            throw new ConflictException(
                    ErrorCode.ROSTER_DUPLICATE_USN,
                    "A student with USN '" + normalizedUsn + "' already exists.");
        }

        Student student = new Student(
                UUID.randomUUID(),
                institutionId,
                departmentId,
                null,
                normalizedUsn,
                normalizedName,
                normalizedEmail,
                admissionYear,
                currentSemesterId,
                resolvedStatus,
                null,
                null);
        try {
            students.insert(student, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException(
                    ErrorCode.ROSTER_DUPLICATE_USN,
                    "A student with USN '" + normalizedUsn + "' already exists.");
        }

        Student saved = students.findById(institutionId, student.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Inserted student could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    @Transactional
    public Student update(
            UUID studentId,
            UUID departmentId,
            String fullName,
            String email,
            Integer admissionYear,
            UUID currentSemesterId,
            StudentStatus status) {

        authorization.requireInstitution(Permission.STUDENT_MANAGE);
        if (studentId == null) {
            throw new ValidationException("studentId", "studentId is required.");
        }
        if (departmentId == null
                && fullName == null
                && email == null
                && admissionYear == null
                && currentSemesterId == null
                && status == null) {
            throw new ValidationException(
                    "request", "At least one updatable field must be provided.");
        }

        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        Student existing = students.findById(institutionId, studentId)
                .orElseThrow(() -> new NotFoundException("Student", studentId));

        UUID updatedDepartment = departmentId == null ? existing.departmentId() : departmentId;
        if (departmentId != null) {
            departments.findById(institutionId, departmentId)
                    .orElseThrow(() -> new NotFoundException("Department", departmentId));
        }

        UUID updatedSemester = currentSemesterId == null
                ? existing.currentSemesterId()
                : currentSemesterId;
        if (currentSemesterId != null) {
            semesters.findById(institutionId, currentSemesterId)
                    .orElseThrow(() -> new NotFoundException("Semester", currentSemesterId));
        }

        String updatedName = fullName == null ? existing.fullName() : normalizeName(fullName);
        String updatedEmail = email == null ? existing.email() : normalizeOptionalEmail(email);
        Integer updatedYear = admissionYear == null
                ? existing.admissionYear()
                : validateAdmissionYear(admissionYear);
        StudentStatus updatedStatus = status == null ? existing.status() : status;

        Student updated = new Student(
                existing.id(),
                existing.institutionId(),
                updatedDepartment,
                existing.userId(),
                existing.usn(),
                updatedName,
                updatedEmail,
                updatedYear,
                updatedSemester,
                updatedStatus,
                existing.createdAt(),
                existing.updatedAt());
        students.update(updated, actorId);

        Student saved = students.findById(institutionId, studentId)
                .orElseThrow(() -> new IllegalStateException(
                        "Updated student could not be read back"));
        audit.recordUpdate(ENTITY, saved.id(), snapshot(existing), snapshot(saved), null);
        return saved;
    }

    private static String normalizeName(String fullName) {
        String normalized = TextNormalizer.required(fullName, "fullName");
        if (normalized.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(
                    "fullName", "fullName must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return normalized;
    }

    private static String normalizeOptionalEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_EMAIL_LENGTH
                || normalized.contains(" ")
                || normalized.indexOf('@') <= 0
                || normalized.indexOf('@') == normalized.length() - 1) {
            throw new ValidationException("email", "email must be a valid email address.");
        }
        return normalized;
    }

    private static Integer validateAdmissionYear(Integer admissionYear) {
        if (admissionYear != null && (admissionYear < 1950 || admissionYear > 2100)) {
            throw new ValidationException(
                    "admissionYear", "admissionYear must be between 1950 and 2100.");
        }
        return admissionYear;
    }

    private static Map<String, Object> snapshot(Student student) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", student.id());
        map.put("institutionId", student.institutionId());
        map.put("departmentId", student.departmentId());
        map.put("usn", student.usn());
        map.put("fullName", student.fullName());
        map.put("status", student.status().name());
        return map;
    }
}
