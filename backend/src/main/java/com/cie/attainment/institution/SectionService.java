package com.cie.attainment.institution;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Section setup.
 *
 * <p>A section is accepted only when its department, academic year and semester all belong to the
 * caller's institution and the semester belongs to the named academic year. Every miss is reported
 * as {@code 404}, never as a cross-institution existence leak.</p>
 */
@Service
public class SectionService {

    static final String ENTITY = "sections";

    private final SectionRepository sections;
    private final DepartmentRepository departments;
    private final AcademicYearRepository academicYears;
    private final SemesterRepository semesters;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public SectionService(
            SectionRepository sections,
            DepartmentRepository departments,
            AcademicYearRepository academicYears,
            SemesterRepository semesters,
            AuthorizationService authorization,
            AuditService audit) {
        this.sections = sections;
        this.departments = departments;
        this.academicYears = academicYears;
        this.semesters = semesters;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Section> list(
            UUID departmentId,
            UUID academicYearId,
            UUID semesterId,
            Pageable pageable) {

        authorization.require(Permission.ACADEMIC_READ);
        return sections.findPage(
                authorization.currentInstitutionId(),
                departmentId,
                academicYearId,
                semesterId,
                pageable);
    }

    @Transactional
    public Section create(
            UUID departmentId,
            UUID academicYearId,
            UUID semesterId,
            String name) {

        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        if (departmentId == null) {
            throw new ValidationException("departmentId", "departmentId is required.");
        }
        if (academicYearId == null) {
            throw new ValidationException("academicYearId", "academicYearId is required.");
        }
        if (semesterId == null) {
            throw new ValidationException("semesterId", "semesterId is required.");
        }
        String normalizedName = TextNormalizer.required(name, "sectionName");

        departments.findById(institutionId, departmentId)
                .orElseThrow(() -> new NotFoundException("Department", departmentId));
        academicYears.findById(institutionId, academicYearId)
                .orElseThrow(() -> new NotFoundException("Academic year", academicYearId));
        Semester semester = semesters.findById(institutionId, semesterId)
                .orElseThrow(() -> new NotFoundException("Semester", semesterId));
        if (!semester.academicYearId().equals(academicYearId)) {
            throw new ValidationException(
                    "semesterId", "semesterId does not belong to the supplied academicYearId.");
        }

        if (sections.exists(departmentId, academicYearId, semesterId, normalizedName)) {
            throw new ConflictException(
                    "Section '" + normalizedName + "' already exists for this academic year"
                            + " and semester.");
        }

        Section section = new Section(
                UUID.randomUUID(),
                departmentId,
                academicYearId,
                semesterId,
                normalizedName,
                null,
                null);
        try {
            sections.insert(section, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException(
                    "Section '" + normalizedName + "' already exists for this academic year"
                            + " and semester.");
        }

        Section saved = sections.findById(institutionId, section.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted section could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    private static Map<String, Object> snapshot(Section section) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", section.id());
        values.put("departmentId", section.departmentId());
        values.put("academicYearId", section.academicYearId());
        values.put("semesterId", section.semesterId());
        values.put("name", section.name());
        return values;
    }
}
