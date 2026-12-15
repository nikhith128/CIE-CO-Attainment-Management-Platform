package com.cie.attainment.excel;

import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.ScopeType;

/** Normalized user row extracted from an admin user-import workbook (FR-USER-006). */
public record UserImportRow(
        int rowNumber,
        String fullName,
        String email,
        String departmentCode,
        String phone,
        RoleCode role,
        ScopeType scopeType) {
}
