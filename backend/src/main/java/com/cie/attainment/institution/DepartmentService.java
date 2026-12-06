package com.cie.attainment.institution;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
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
 * Department setup.
 *
 * <p>The institution is always taken from the authenticated caller, never from the request body, so
 * a client cannot create or read another institution's departments. Writes require institution-wide
 * scope; the permission also has a coarse {@code @PreAuthorize} check on the controller.</p>
 */
@Service
public class DepartmentService {

    static final String ENTITY = "departments";

    private final DepartmentRepository departments;
    private final AuthorizationService authorization;
    private final AuditService audit;

    public DepartmentService(
            DepartmentRepository departments,
            AuthorizationService authorization,
            AuditService audit) {
        this.departments = departments;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Department> list(Pageable pageable) {
        authorization.require(Permission.DEPARTMENT_READ);
        return departments.findPage(authorization.currentInstitutionId(), pageable);
    }

    @Transactional
    public Department create(String name, String code) {
        authorization.requireInstitution(Permission.DEPARTMENT_MANAGE);
        UUID institutionId = authorization.currentInstitutionId();
        UUID actorId = authorization.currentUserId();

        String normalizedName = TextNormalizer.required(name, "name");
        String normalizedCode = TextNormalizer.code(code, "code");

        if (departments.existsByCode(institutionId, normalizedCode)) {
            throw new ConflictException("Department code already exists.");
        }

        Department department = new Department(
                UUID.randomUUID(), institutionId, normalizedName, normalizedCode, null, null);
        try {
            departments.insert(department, actorId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("Department code already exists.");
        }

        Department saved = departments.findById(institutionId, department.id())
                .orElseThrow(() -> new IllegalStateException(
                        "An inserted department could not be read back"));
        audit.recordCreate(ENTITY, saved.id(), snapshot(saved));
        return saved;
    }

    private static Map<String, Object> snapshot(Department department) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", department.id());
        values.put("institutionId", department.institutionId());
        values.put("name", department.name());
        values.put("code", department.code());
        return values;
    }
}
