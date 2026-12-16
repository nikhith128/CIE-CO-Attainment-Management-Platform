package com.cie.attainment.auth.permission;

/**
 * Every permission the platform checks, with the scope breadth it requires.
 *
 * <p>Codes follow {@code docs/03} §7 ({@code resource:action[:scope]}). The strings with no scope
 * suffix are the ones {@code docs/10} §6.2 uses for reference-data reads; they require only an
 * authenticated grant ({@link RequiredScope#ANY}). Explicit constants are used instead of a
 * wildcard evaluator, as {@code docs/03} §7 requires.</p>
 *
 * <p>This list covers authentication, the Member 1 setup/configuration endpoints and the
 * cross-role checks needed to prove the scope model. Later modules add their own constants here
 * when they add the matching endpoints; a permission is never granted by string pattern.</p>
 */
public enum Permission {

    // --- Institution and academic setup ---
    INSTITUTION_READ("institution:read", RequiredScope.ANY),
    INSTITUTION_MANAGE("institution:manage", RequiredScope.INSTITUTION),
    DEPARTMENT_READ("department:read", RequiredScope.ANY),
    DEPARTMENT_MANAGE("department:manage:institution", RequiredScope.INSTITUTION),
    ACADEMIC_READ("academic:read", RequiredScope.ANY),
    USER_READ_SELF("user:read:self", RequiredScope.SELF),
    USER_MANAGE("user:manage:institution", RequiredScope.INSTITUTION),
    CONFIG_READ("config:read", RequiredScope.ANY),
    CONFIG_MANAGE("config:manage:institution", RequiredScope.INSTITUTION),
    CONFIG_APPROVE("config:approve:institution", RequiredScope.INSTITUTION),

    // --- Courses and delivery ---
    COURSE_READ("course:read", RequiredScope.ANY),
    COURSE_CREATE("course:create", RequiredScope.INSTITUTION),
    COURSE_READ_SCOPED("course:read:course", RequiredScope.COURSE),
    COURSE_UPDATE("course:update:course", RequiredScope.COURSE),
    COURSE_READ_DEPARTMENT("course:read:department", RequiredScope.DEPARTMENT),
    STUDENT_READ("student:read", RequiredScope.ANY),
    STUDENT_MANAGE("student:manage:institution", RequiredScope.INSTITUTION),
    ROSTER_READ("roster:read:course", RequiredScope.COURSE),
    ROSTER_WRITE("roster:write:course", RequiredScope.COURSE),
    ASSESSMENT_READ("assessment:read:course", RequiredScope.COURSE),
    ASSESSMENT_MANAGE("assessment:manage:course", RequiredScope.COURSE),
    ASSESSMENT_PUBLISH("assessment:publish:course", RequiredScope.COURSE),
    ASSESSMENT_SUBMIT("assessment:submit:course", RequiredScope.COURSE),
    ASSESSMENT_LOCK("assessment:lock:course", RequiredScope.COURSE),
    MARKS_READ("marks:read:course", RequiredScope.COURSE),
    MARKS_WRITE("marks:write:course", RequiredScope.COURSE),
    MARKS_UNLOCK("marks:unlock:institution", RequiredScope.INSTITUTION),
    MARKS_UNLOCK_COURSE("marks:unlock:course", RequiredScope.COURSE),
    MARKS_READ_SELF("marks:read:self", RequiredScope.SELF),
    ATTENDANCE_READ("attendance:read:course", RequiredScope.COURSE),
    ATTENDANCE_WRITE("attendance:write:course", RequiredScope.COURSE),
    MAPPING_READ("mapping:read:course", RequiredScope.COURSE),
    MAPPING_WRITE("mapping:write:course", RequiredScope.COURSE),
    CALCULATION_RUN("calculation:run:course", RequiredScope.COURSE),
    CALCULATION_READ("calculation:read:course", RequiredScope.COURSE),
    ATTAINMENT_READ("attainment:read:course", RequiredScope.COURSE),
    ATTAINMENT_READ_DEPARTMENT("attainment:read:department", RequiredScope.DEPARTMENT),
    ACTIONPLAN_READ("actionplan:read:course", RequiredScope.COURSE),
    ACTIONPLAN_WRITE("actionplan:write:course", RequiredScope.COURSE),
    ACTIONPLAN_READ_DEPARTMENT("actionplan:read:department", RequiredScope.DEPARTMENT),
    ACTIONPLAN_SUBMIT("actionplan:submit:course", RequiredScope.COURSE),
    REPORT_READ_COURSE("report:read:course", RequiredScope.COURSE),
    REPORT_READ_DEPARTMENT("report:read:department", RequiredScope.DEPARTMENT),
    REPORT_EXPORT_COURSE("report:export:course", RequiredScope.COURSE),
    REPORT_READ_SELF("report:read:self", RequiredScope.SELF),

    // --- Review, audit and operations ---
    REVIEW_APPROVE("review:approve:department", RequiredScope.DEPARTMENT),
    AUDIT_READ("audit:read:institution", RequiredScope.INSTITUTION),
    AUDIT_READ_DEPARTMENT("audit:read:department", RequiredScope.DEPARTMENT),
    JOB_MANAGE("job:manage:institution", RequiredScope.INSTITUTION),
    SURVEY_READ("survey:read:course", RequiredScope.COURSE),
    SURVEY_MANAGE("survey:manage:course", RequiredScope.COURSE),
    SURVEY_RESPOND_SELF("survey:respond:self", RequiredScope.SELF);

    private final String code;
    private final RequiredScope requiredScope;

    Permission(String code, RequiredScope requiredScope) {
        this.code = code;
        this.requiredScope = requiredScope;
    }

    public String code() {
        return code;
    }

    public RequiredScope requiredScope() {
        return requiredScope;
    }
}
