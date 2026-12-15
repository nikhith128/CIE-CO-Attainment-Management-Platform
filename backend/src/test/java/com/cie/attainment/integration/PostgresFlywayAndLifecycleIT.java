package com.cie.attainment.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentCategory;
import com.cie.attainment.assessment.AssessmentQuestion;
import com.cie.attainment.assessment.AssessmentQuestionRepository;
import com.cie.attainment.assessment.AssessmentRepository;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.assessment.AssessmentTemplateRepository;
import com.cie.attainment.assessment.QuestionChoiceGroup;
import com.cie.attainment.assessment.QuestionChoiceGroupRepository;
import com.cie.attainment.assessment.QuestionCoMappingRepository;
import com.cie.attainment.assessment.SelectionRule;
import com.cie.attainment.audit.AuditLogRepository;
import com.cie.attainment.auth.identity.JdbcUserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserManagementRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.password.PasswordResetTokenRepository;
import com.cie.attainment.auth.token.JdbcRevokedTokenRepository;
import com.cie.attainment.common.idempotency.IdempotencyScope;
import com.cie.attainment.common.idempotency.JdbcIdempotencyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.CoAverageBlankRule;
import com.cie.attainment.configuration.JdbcCalculationPolicyRepository;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PoPsoCombineRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.course.CoPoMappingRepository;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcome;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYear;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.AcademicYearStatus;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import com.cie.attainment.institution.InstitutionRepository;
import com.cie.attainment.institution.Semester;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.jobs.ImportJobRepository;
import com.cie.attainment.marks.AttendanceRecord;
import com.cie.attainment.marks.AttendanceRepository;
import com.cie.attainment.marks.EntrySource;
import com.cie.attainment.marks.MarkStatus;
import com.cie.attainment.marks.StudentMark;
import com.cie.attainment.marks.StudentMarkRepository;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.EnrollmentStatus;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Full PostgreSQL + Flyway ({@code V1}–{@code V14}) integration test executed only under Maven
 * profile {@code -Pintegration}.
 *
 * <p>Targets {@code DB_URL}/{@code DB_USERNAME}/{@code DB_PASSWORD} when configured, or falls back
 * to a Testcontainers PostgreSQL 17 instance when Docker is available.</p>
 */
@SpringBootTest
@ActiveProfiles("integration")
@ExtendWith(PostgresFlywayAndLifecycleIT.PostgresAvailableCondition.class)
class PostgresFlywayAndLifecycleIT {

    private static PostgreSQLContainer<?> container;

    static boolean hasExternalDb() {
        String url = System.getenv("DB_URL");
        String password = System.getenv("DB_PASSWORD");
        return url != null && !url.isBlank() && password != null && !password.isBlank();
    }

    static class PostgresAvailableCondition implements ExecutionCondition {
        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            if (hasExternalDb()) {
                return ConditionEvaluationResult.enabled("Using external DB_URL");
            }
            if (DockerClientFactory.instance().isDockerAvailable()) {
                return ConditionEvaluationResult.enabled("Using Docker Testcontainers");
            }
            return ConditionEvaluationResult.disabled(
                    "Requires either DB_URL + DB_PASSWORD or Docker Desktop");
        }
    }

    @DynamicPropertySource
    static void dataSourceProperties(DynamicPropertyRegistry registry) {
        if (hasExternalDb()) {
            registry.add("spring.datasource.url", () -> System.getenv("DB_URL"));
            registry.add("spring.datasource.username",
                    () -> System.getenv().getOrDefault("DB_USERNAME", "cie_app"));
            registry.add("spring.datasource.password", () -> System.getenv("DB_PASSWORD"));
        } else {
            if (container == null) {
                container = new PostgreSQLContainer<>("postgres:17-alpine")
                        .withDatabaseName("cie_attainment_it")
                        .withUsername("cie_app")
                        .withPassword("cie_it_secret");
                container.start();
            }
            registry.add("spring.datasource.url", container::getJdbcUrl);
            registry.add("spring.datasource.username", container::getUsername);
            registry.add("spring.datasource.password", container::getPassword);
        }
    }

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private JdbcRevokedTokenRepository revokedTokens;

    @Autowired
    private JdbcIdempotencyRepository idempotencyKeys;

    @Autowired
    private JdbcUserRoleGrantRepository grants;

    @Autowired
    private JdbcCalculationPolicyRepository policies;

    @Autowired
    private InstitutionRepository institutions;

    @Autowired
    private DepartmentRepository departments;

    @Autowired
    private UserManagementRepository userManagement;

    @Autowired
    private PasswordResetTokenRepository resetTokens;

    @Autowired
    private AuditLogRepository auditLogs;

    @Autowired
    private StudentRepository students;

    @Autowired
    private EnrollmentRepository enrollments;

    @Autowired
    private ImportJobRepository importJobs;

    @Autowired
    private AssessmentTemplateRepository assessmentTemplates;

    @Autowired
    private AssessmentRepository assessments;

    @Autowired
    private QuestionChoiceGroupRepository choiceGroups;

    @Autowired
    private AssessmentQuestionRepository assessmentQuestions;

    @Autowired
    private QuestionCoMappingRepository questionCoMappings;

    @Autowired
    private CoPoMappingRepository coPoMappings;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private CourseOutcomeRepository courseOutcomes;

    @Autowired
    private AcademicYearRepository academicYears;

    @Autowired
    private SemesterRepository semesters;

    @Autowired
    private StudentMarkRepository studentMarks;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Test
    void flywayMigrationsAuditAppendOnlyTokenRevocationAndIdempotencyWorkAgainstPostgres() {
        Integer migrationCount = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success = true",
                Map.of(),
                Integer.class);
        assertThat(migrationCount).isGreaterThanOrEqualTo(15);

        assertThat(jdbc.queryForObject(
                "SELECT to_regclass('public.password_reset_tokens') IS NOT NULL",
                Map.of(),
                Boolean.class)).isTrue();

        // V13: the run header now exists and is the FK target for every result table.
        assertThat(jdbc.queryForObject(
                "SELECT to_regclass('public.calculation_runs') IS NOT NULL",
                Map.of(),
                Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE indexname = 'uq_run_current'",
                Map.of(),
                Integer.class)).isEqualTo(1);

        Integer unvalidatedConstraints = jdbc.queryForObject(
                "SELECT count(*) FROM pg_constraint WHERE conname IN"
                        + " ('fk_scr_run','fk_cca_run','fk_ppr_run','ck_policy_thresholds',"
                        + "  'ck_choice_groups_pick','ck_survey_responses_rating','ck_ppr_basis')"
                        + " AND NOT convalidated",
                Map.of(),
                Integer.class);
        assertThat(unvalidatedConstraints).isEqualTo(7);

        UUID institutionId = UUID.randomUUID();
        String instCode = "IT_" + institutionId.toString().substring(0, 8).toUpperCase();
        jdbc.update(
                "INSERT INTO institutions (id, name, code) VALUES (:id, 'Test Inst', :code)",
                new MapSqlParameterSource("id", institutionId).addValue("code", instCode));

        UUID userId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO users (id, institution_id, full_name, email, status)"
                        + " VALUES (:id, :inst, 'IT Admin', :email, 'ACTIVE')",
                new MapSqlParameterSource("id", userId)
                        .addValue("inst", institutionId)
                        .addValue("email", "it-admin-" + userId + "@example.edu"));

        // Token revocation + expiry purge
        UUID jti = UUID.randomUUID();
        Instant now = Instant.now();
        revokedTokens.revoke(jti, userId, now, now.plusSeconds(3600), "LOGOUT");
        assertThat(revokedTokens.existsByJti(jti)).isTrue();
        assertThat(revokedTokens.purgeExpired(now.plusSeconds(3601))).isGreaterThanOrEqualTo(1);

        // Idempotency key reserve + complete + replay check
        IdempotencyScope scope = new IdempotencyScope(
                institutionId, userId, "POST", "/api/departments", UUID.randomUUID().toString());
        assertThat(idempotencyKeys.tryStart(scope, "hash-1", Duration.ofHours(24))).isTrue();
        idempotencyKeys.complete(scope, 201, "{\"ok\":true}");
        assertThat(idempotencyKeys.find(scope))
                .isPresent()
                .get()
                .satisfies(stored -> assertThat(stored.responseStatus()).isEqualTo(201));

        // audit_logs must remain append-only
        UUID auditId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO audit_logs (id, institution_id, user_id, entity_name, action_type)"
                        + " VALUES (:id, :inst, :user, 'users', 'OTHER')",
                new MapSqlParameterSource("id", auditId)
                        .addValue("inst", institutionId)
                        .addValue("user", userId));
        assertThatThrownBy(() -> jdbc.update(
                "DELETE FROM audit_logs WHERE id = :id",
                Map.of("id", auditId)))
                .isInstanceOf(DataIntegrityViolationException.class);

        // V14: documented actions that the original CHECK rejected must now be recorded verbatim.
        jdbc.update(
                "INSERT INTO audit_logs (institution_id, user_id, entity_name, action_type)"
                        + " VALUES (:inst, :user, 'student_marks', 'MARKS_UPDATED')",
                new MapSqlParameterSource("inst", institutionId).addValue("user", userId));

        // Verify union query on grants runs cleanly against PostgreSQL
        List<UserRoleGrant> userGrants = grants.findActiveGrants(userId);
        assertThat(userGrants).isEmpty();

        // Policy draft insert + approve + overlap exclusion check
        UUID policyId = UUID.randomUUID();
        CalculationPolicyVersion draft = new CalculationPolicyVersion(
                policyId, institutionId, 1, "IT Policy", PolicyStatus.DRAFT,
                new BigDecimal("50.00"), new BigDecimal("50.00"),
                new BigDecimal("90.00"), new BigDecimal("10.00"),
                new BigDecimal("60.00"),
                new BigDecimal("50.00"), new BigDecimal("60.00"), new BigDecimal("70.00"),
                PolicyRoundingMode.ROUNDUP, 2,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                MarkInclusionRule.EXCLUDE_FROM_DENOMINATOR,
                Map.of("source", "CIE_I_SEE", "max_marks", 50),
                PoPsoCombineRule.SEPARATE,
                CoAverageBlankRule.EXCLUDE_BLANK,
                Map.of(),
                LocalDate.of(2026, 8, 1),
                null,
                null,
                null,
                "IT draft",
                null,
                null);
        policies.insertDraft(draft, userId);
        policies.approve(institutionId, policyId, userId, Instant.now());
        assertThat(policies.findOverlappingApprovedIds(
                institutionId, UUID.randomUUID(), LocalDate.of(2026, 9, 1), null))
                .containsExactly(policyId);

        // Phase 1 tail JDBC repositories smoke check against real PostgreSQL (V1-V15)
        assertThat(institutions.findById(institutionId)).isPresent();
        UUID deptId = UUID.randomUUID();
        departments.insert(new Department(deptId, institutionId, "CSE", "CSE", null, null), userId);
        assertThat(userManagement.findPage(institutionId, null, null, null, null, PageRequest.of(0, 10))
                .getTotalElements()).isGreaterThanOrEqualTo(1);

        String resetHash = "it-reset-hash-" + UUID.randomUUID();
        resetTokens.insert(
                UUID.randomUUID(), institutionId, userId, resetHash, now.plusSeconds(600), "127.0.0.1", userId);
        assertThat(resetTokens.findByTokenHash(resetHash)).isPresent();

        assertThat(auditLogs.findPage(
                institutionId, null, null, null, null, null, null, null, PageRequest.of(0, 10))
                .getTotalElements()).isGreaterThanOrEqualTo(1);

        UUID studentId = UUID.randomUUID();
        students.insert(new Student(
                studentId, institutionId, deptId, null, "1RV23CS999", "IT Student",
                null, 2023, null, StudentStatus.ACTIVE, null, null), userId);
        assertThat(students.findByUsn(institutionId, "1RV23CS999")).isPresent();
        assertThat(importJobs.findPage(institutionId, null, null, null, PageRequest.of(0, 10))).isEmpty();
        assertThat(enrollments.findEnrolledStudentIds(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()))
                .isEmpty();

        // Phase 2 JDBC repositories smoke check against PostgreSQL
        assertThat(assessmentTemplates.findVisible(institutionId, null, null, PageRequest.of(0, 10))
                .getTotalElements()).isGreaterThanOrEqualTo(5);

        UUID yearId = UUID.randomUUID();
        academicYears.insert(new AcademicYear(
                yearId, institutionId, "2026-27-IT",
                LocalDate.of(2026, 8, 1), LocalDate.of(2027, 6, 30),
                AcademicYearStatus.ACTIVE, now, now), userId);
        UUID semId = UUID.randomUUID();
        semesters.insert(new Semester(
                semId, yearId, 3, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31), now, now), userId);
        UUID courseId = UUID.randomUUID();
        courses.insert(new Course(
                courseId, deptId, "1BCS302IT", "OOPJ IT", new BigDecimal("4.00"), "THEORY", 6, now, now), userId);
        UUID coId = UUID.randomUUID();
        courseOutcomes.insert(new CourseOutcome(
                coId, courseId, 1, "CO1", "Explain OOP", new BigDecimal("60.00"), now, now), userId);
        enrollments.insert(
                UUID.randomUUID(), studentId, courseId, yearId, semId, null,
                LocalDate.of(2026, 8, 1), EnrollmentStatus.ACTIVE, userId);

        UUID assessmentId = UUID.randomUUID();
        assessments.insert(new Assessment(
                assessmentId, courseId, deptId, yearId, semId, null, null, null,
                "CIE_I", AssessmentCategory.FORMATIVE, "CIE-I IT", null, null,
                AssessmentStatus.DRAFT, new BigDecimal("50.00"), null, "{}", null, null, now, now), userId);
        UUID groupId = UUID.randomUUID();
        choiceGroups.insert(new QuestionChoiceGroup(
                groupId, assessmentId, 1, "Group 1", SelectionRule.BEST_OF, 1, "{}", null, now, now), userId);
        UUID questionId = UUID.randomUUID();
        assessmentQuestions.insert(new AssessmentQuestion(
                questionId, assessmentId, groupId, "Q1", 1, "1a", 1, "a", null, new BigDecimal("8.00"), now, now), userId);
        assertThat(questionCoMappings.findActiveByAssessmentId(assessmentId)).isEmpty();
        assertThat(coPoMappings.findActiveByCourse(institutionId, courseId)).isEmpty();

        studentMarks.upsert(new StudentMark(
                UUID.randomUUID(), studentId, assessmentId, questionId,
                new BigDecimal("6.50"), new BigDecimal("8.00"),
                MarkStatus.ENTERED, EntrySource.MANUAL, null, null, now, now), userId);
        studentMarks.upsert(new StudentMark(
                UUID.randomUUID(), studentId, assessmentId, questionId,
                null, new BigDecimal("8.00"),
                MarkStatus.ABSENT, EntrySource.MANUAL, null, null, now, now), userId);
        assertThat(studentMarks.findByAssessmentId(assessmentId))
                .singleElement()
                .satisfies(m -> assertThat(m.markStatus()).isEqualTo(MarkStatus.ABSENT));

        attendanceRepository.upsert(new AttendanceRecord(
                UUID.randomUUID(), studentId, "1RV23CS999", "IT Student",
                courseId, yearId, semId, null, 36, 40, null, EntrySource.MANUAL, null, now, now), userId);
        assertThat(attendanceRepository.findByCourseOffering(institutionId, courseId, yearId, semId, null))
                .singleElement()
                .satisfies(a -> assertThat(a.attendancePercent()).isEqualByComparingTo("90.00"));
    }
}
