package com.cie.attainment.auth.identity;

/** The four confirmed roles (docs/03 §1). Role grants are stored in {@code user_role}. */
public enum RoleCode {
    SYSTEM_ADMIN,
    HOD_REVIEWER,
    COURSE_FACULTY,
    STUDENT
}
