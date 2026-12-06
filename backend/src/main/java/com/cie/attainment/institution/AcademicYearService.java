package com.cie.attainment.institution;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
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
 * Academic-year setup.
 *
 * <p>The institution always comes from the authenticated caller. Creating a year needs
 * institution-wide configuration scope; reading the calendar needs only an authenticated grant.</p>
 */
@Service
public class AcademicYearService {

    static final String ENTITY = "academic_years";

    private final AcademicYearRepository academicYears;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public AcademicYearService(
            AcademicYearRepository academicYears,
            AuthorizationService authorization,
            AuditService audit) {
        this.academicYears = academicYears;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<AcademicYear> list(Pageable pageable) {
        authorization.require(Permission.ACADEMIC_READ);
        return academicYears.findPage(authorization.currentInstitutionId(), pageable);
    }

    @Transactional
    public AcademicYear create(
            String yearName,
            LocalDate startDate,
            LocalDate endDate,
            AcademicYearStatus status) {

        authorization.requireInstitution(Permission.CONFIG_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        String normalizedName = TextNormalizer.required(yearName, "yearName");
        if (startDate == null) {
            throw new ValidationException("startDate", "startDate is required.");
        }
        if (endDate == null) {
            throw new ValidationException("endDate", "endDate is required.");
        }
        if (!endDate.isAfter(startDate)) {
            throw new ValidationException("endDate", "endDate must be after startDate.");
        }

        if (academicYears.existsByYearName(institutionId, normalizedName)) {
            throw new ConflictException("Academic year already exists.");
        }

        AcademicYear academicYear = new AcademicYear(
                UUID.randomUUID(),
                institutionId,
                normalizedName,
                startDate,
                endDate,
                status == null ? AcademicYearStatus.UPCOMING : status,
                null,
                null);
        try {
            academicYears.insert(academicYear, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("Academic year already exists.");
        }

        AcademicYear saved = academicYears.findById(institutionId, academicYear.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted academic year could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    private static Map<String, Object> snapshot(AcademicYear academicYear) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", academicYear.id());
        values.put("institutionId", academicYear.institutionId());
        values.put("yearName", academicYear.yearName());
        values.put("startDate", academicYear.startDate());
        values.put("endDate", academicYear.endDate());
        values.put("status", academicYear.status().name());
        return values;
    }
}
