package com.cie.attainment.institution;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Semester setup.
 *
 * <p>A semester always belongs to an academic year of the caller's institution; a cross-institution
 * id is reported as not found, never as forbidden, so existence is not leaked.</p>
 */
@Service
public class SemesterService {

    static final String ENTITY = "semesters";

    private final SemesterRepository semesters;
    private final AcademicYearRepository academicYears;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public SemesterService(
            SemesterRepository semesters,
            AcademicYearRepository academicYears,
            AuthorizationService authorization,
            AuditService audit) {
        this.semesters = semesters;
        this.academicYears = academicYears;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Semester> list(UUID academicYearId, Pageable pageable) {
        authorization.require(Permission.ACADEMIC_READ);
        UUID institutionId = authorization.currentInstitutionId();
        if (academicYearId != null) {
            academicYears.findById(institutionId, academicYearId)
                    .orElseThrow(() -> new NotFoundException("Academic year", academicYearId));
        }
        return semesters.findPage(institutionId, academicYearId, pageable);
    }

    @Transactional
    public Semester create(
            UUID academicYearId,
            int semesterNumber,
            LocalDate startDate,
            LocalDate endDate) {

        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        if (semesterNumber < 1 || semesterNumber > 12) {
            throw new ValidationException(
                    "semesterNumber", "semesterNumber must be between 1 and 12.");
        }
        if (startDate != null && endDate != null && !endDate.isAfter(startDate)) {
            throw new ValidationException("endDate", "endDate must be after startDate.");
        }
        if (academicYearId == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("Academic year", academicYearId));

        if (semesters.existsByNumber(academicYearId, semesterNumber)) {
            throw new ConflictException(
                    "Semester " + semesterNumber + " already exists for this academic year.");
        }

        Semester semester = new Semester(
                UUID.randomUUID(),
                academicYearId,
                semesterNumber,
                startDate,
                endDate,
                null,
                null);
        try {
            semesters.insert(semester, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException(
                    "Semester " + semesterNumber + " already exists for this academic year.");
        }

        Semester saved = semesters.findById(institutionId, semester.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted semester could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    private static Map<String, Object> snapshot(Semester semester) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", semester.id());
        values.put("academicYearId", semester.academicYearId());
        values.put("semesterNumber", semester.semesterNumber());
        values.put("startDate", semester.startDate());
        values.put("endDate", semester.endDate());
        return values;
    }
}
