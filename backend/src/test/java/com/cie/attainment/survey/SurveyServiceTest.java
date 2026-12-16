package com.cie.attainment.survey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseOutcomeRepository;
import com.cie.attainment.course.CourseRepository;
import com.cie.attainment.institution.AcademicYearRepository;
import com.cie.attainment.institution.SemesterRepository;
import com.cie.attainment.student.EnrollmentRepository;
import com.cie.attainment.student.Student;
import com.cie.attainment.student.StudentRepository;
import com.cie.attainment.student.StudentStatus;
import com.cie.attainment.survey.SurveyService.AnswerInput;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SurveyServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID COURSE_ID = UUID.randomUUID();
    private static final UUID YEAR_ID = UUID.randomUUID();
    private static final UUID SEM_ID = UUID.randomUUID();
    private static final UUID SURVEY_ID = UUID.randomUUID();
    private static final UUID Q1_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T05:00:00Z");

    private SurveyRepository surveys;
    private StudentRepository students;
    private EnrollmentRepository enrollments;
    private SurveyService service;

    @BeforeEach
    void setUp() {
        surveys = mock(SurveyRepository.class);
        CourseRepository courses = mock(CourseRepository.class);
        CourseOutcomeRepository courseOutcomes = mock(CourseOutcomeRepository.class);
        AcademicYearRepository academicYears = mock(AcademicYearRepository.class);
        SemesterRepository semesters = mock(SemesterRepository.class);
        students = mock(StudentRepository.class);
        enrollments = mock(EnrollmentRepository.class);
        AuthorizationService auth = mock(AuthorizationService.class);
        AuditService audit = mock(AuditService.class);

        when(auth.currentInstitutionId()).thenReturn(INST_ID);
        when(auth.currentUserId()).thenReturn(USER_ID);
        when(courses.findById(INST_ID, COURSE_ID)).thenReturn(Optional.of(new Course(
                COURSE_ID, DEPT_ID, "1BCS302", "OOPJ", new BigDecimal("4.00"), "CORE", 5, NOW, NOW)));
        when(students.findByUserId(INST_ID, USER_ID)).thenReturn(Optional.of(new Student(
                STUDENT_ID, INST_ID, DEPT_ID, USER_ID, "1BM24CS001", "Student", "s@college.edu",
                2024, SEM_ID, StudentStatus.ACTIVE, NOW, NOW)));
        when(enrollments.existsEnrollment(STUDENT_ID, COURSE_ID, YEAR_ID, SEM_ID)).thenReturn(true);

        service = new SurveyService(
                surveys, courses, courseOutcomes, academicYears, semesters, students, enrollments,
                auth, audit, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @SuppressWarnings("unchecked")
    void anonymousSubmissionStripsStudentIdAndBlocksDuplicatesAndClosedWindow() {
        SurveyTemplate anonSurvey = new SurveyTemplate(
                SURVEY_ID, INST_ID, null, COURSE_ID, YEAR_ID, SEM_ID, null,
                "CES", null, 1, SurveyStatus.PUBLISHED, SurveyAnonymityMode.ANONYMOUS,
                List.of(Map.of("value", 0, "label", "Zero"), Map.of("value", 4, "label", "Four")),
                NOW.minusSeconds(3600), NOW.plusSeconds(3600), false, NOW, NOW);
        SurveyQuestion q1 = new SurveyQuestion(
                Q1_ID, SURVEY_ID, 1, "Rate CO1", SurveyQuestionType.RATING,
                null, null, true, null, true, NOW, NOW);

        when(surveys.findById(INST_ID, SURVEY_ID)).thenReturn(Optional.of(anonSurvey));
        when(surveys.findQuestions(SURVEY_ID)).thenReturn(List.of(q1));
        when(surveys.hasRespondentSubmitted(SURVEY_ID, STUDENT_ID)).thenReturn(false);

        // Invalid rating 5 rejected
        assertThatThrownBy(() -> service.submitResponse(SURVEY_ID, List.of(new AnswerInput(Q1_ID, 5, null, null))))
                .isInstanceOf(ValidationException.class);

        // Valid rating 4 stored without student_id
        var resp = service.submitResponse(SURVEY_ID, List.of(new AnswerInput(Q1_ID, 4, null, null)));
        assertThat(resp.submitted()).isTrue();
        assertThat(resp.anonymityMode()).isEqualTo(SurveyAnonymityMode.ANONYMOUS);
        assertThat(resp.answers()).isEmpty();

        ArgumentCaptor<List<SurveyResponseAnswer>> captor = ArgumentCaptor.forClass(List.class);
        verify(surveys).insertRespondent(any(), eq(SURVEY_ID), eq(STUDENT_ID), eq(NOW), eq(USER_ID));
        verify(surveys).insertResponses(captor.capture(), eq(USER_ID));
        assertThat(captor.getValue().get(0).studentId()).isNull();

        // Duplicate response rejected
        when(surveys.hasRespondentSubmitted(SURVEY_ID, STUDENT_ID)).thenReturn(true);
        assertThatThrownBy(() -> service.submitResponse(SURVEY_ID, List.of(new AnswerInput(Q1_ID, 4, null, null))))
                .isInstanceOf(ConflictException.class)
                .extracting(e -> ((ConflictException) e).errorCode())
                .isEqualTo(ErrorCode.SURVEY_DUPLICATE_RESPONSE);

        // Closed window rejected
        SurveyTemplate expired = new SurveyTemplate(
                SURVEY_ID, INST_ID, null, COURSE_ID, YEAR_ID, SEM_ID, null,
                "CES", null, 1, SurveyStatus.PUBLISHED, SurveyAnonymityMode.ANONYMOUS,
                List.of(), NOW.minusSeconds(7200), NOW.minusSeconds(60), false, NOW, NOW);
        when(surveys.findById(INST_ID, SURVEY_ID)).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.submitResponse(SURVEY_ID, List.of(new AnswerInput(Q1_ID, 4, null, null))))
                .isInstanceOf(ConflictException.class)
                .extracting(e -> ((ConflictException) e).errorCode())
                .isEqualTo(ErrorCode.SURVEY_CLOSED);
    }

    @Test
    void analyticsReturnsRawDistributionAndDefersIndirectAttainmentUntilOqsApproved() {
        SurveyTemplate survey = new SurveyTemplate(
                SURVEY_ID, INST_ID, null, COURSE_ID, YEAR_ID, SEM_ID, null,
                "CES", null, 1, SurveyStatus.CLOSED, SurveyAnonymityMode.ANONYMOUS,
                List.of(), NOW.minusSeconds(3600), NOW.minusSeconds(60), false, NOW, NOW);
        SurveyQuestion q1 = new SurveyQuestion(
                Q1_ID, SURVEY_ID, 1, "Rate CO1", SurveyQuestionType.RATING,
                null, null, true, null, true, NOW, NOW);

        when(surveys.findById(INST_ID, SURVEY_ID)).thenReturn(Optional.of(survey));
        when(surveys.findQuestions(SURVEY_ID)).thenReturn(List.of(q1));
        when(surveys.countRespondents(SURVEY_ID)).thenReturn(2L);
        when(enrollments.findEnrolledStudentIds(COURSE_ID, YEAR_ID, SEM_ID))
                .thenReturn(Set.of(STUDENT_ID, UUID.randomUUID(), UUID.randomUUID()));
        when(surveys.countRatingDistribution(SURVEY_ID)).thenReturn(Map.of(Q1_ID, Map.of(3, 1L, 4, 1L)));

        var analytics = service.getAnalytics(SURVEY_ID);
        assertThat(analytics.respondentCount()).isEqualTo(2L);
        assertThat(analytics.enrolledCount()).isEqualTo(3L);
        assertThat(analytics.responseRatePercent()).isEqualByComparingTo("66.67");
        assertThat(analytics.indirectAttainmentStatus()).isEqualTo("PROVISIONAL_COMPUTED");
        // Ratings {3:1, 4:1} -> (3 + 4) / (2 * 4) * 100 = 87.50% -> level 3
        assertThat(analytics.indirectPercent()).isEqualByComparingTo("87.50");
        assertThat(analytics.indirectLevel()).isEqualByComparingTo("3");
        assertThat(analytics.questions().get(0).ratingCounts()).containsEntry(4, 1L);

        // Below 50% response rate -> insufficient
        when(surveys.countRespondents(SURVEY_ID)).thenReturn(1L);
        var lowRate = service.getAnalytics(SURVEY_ID);
        assertThat(lowRate.indirectAttainmentStatus()).isEqualTo("PROVISIONAL_INSUFFICIENT_RESPONSE_RATE");
        assertThat(lowRate.indirectPercent()).isNull();
        assertThat(lowRate.indirectLevel()).isNull();
    }
}
