package com.cie.attainment.institution.web.dto;

import com.cie.attainment.institution.Department;
import java.time.Instant;
import java.util.UUID;

/** Department representation returned by the setup endpoints. */
public record DepartmentResponse(
        UUID id,
        UUID institutionId,
        String name,
        String code,
        Instant createdAt,
        Instant updatedAt) {

    public static DepartmentResponse from(Department department) {
        return new DepartmentResponse(
                department.id(),
                department.institutionId(),
                department.name(),
                department.code(),
                department.createdAt(),
                department.updatedAt());
    }
}
