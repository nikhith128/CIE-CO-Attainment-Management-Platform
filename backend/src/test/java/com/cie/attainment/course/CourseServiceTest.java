package com.cie.attainment.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.audit.AuditService;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.institution.Department;
import com.cie.attainment.institution.DepartmentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class CourseServiceTest {

    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();

    @Mock
    private CourseRepository courses;

    @Mock
    private DepartmentRepository departments;

    @Mock
    private AuthorizationService authorization;

    @Mock
    private AuditService audit;

    private CourseService service;

    @BeforeEach
    void setUp() {
        service = new CourseService(courses, departments, authorization, audit);
    }

    @Test
    void listWithUnknownDepartmentReturnsNotFound() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.list(DEPARTMENT_ID, PageRequest.of(0, 25)))
                .isInstanceOf(NotFoundException.class);

        verify(authorization).require(Permission.COURSE_READ);
        verifyNoInteractions(courses);
    }

    @Test
    void createAcceptsConfigurableCoCountNormalizesCodeAndAudits() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        when(courses.existsByCode(DEPARTMENT_ID, "1BCS302")).thenReturn(false);

        ArgumentCaptor<Course> inserted = ArgumentCaptor.forClass(Course.class);
        when(courses.findById(eq(INSTITUTION_ID), any())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(1);
            return Optional.of(new Course(
                    id, DEPARTMENT_ID, "1BCS302", "Object Oriented Programming",
                    new BigDecimal("4.00"), "IPCC", 6, Instant.now(), Instant.now()));
        });

        Course created = service.create(
                DEPARTMENT_ID, " 1bcs302 ", " Object Oriented Programming ",
                new BigDecimal("4.00"), " IPCC ", 6);

        verify(authorization).requireInstitution(Permission.COURSE_CREATE);
        verify(courses).insert(inserted.capture(), eq(ACTOR_ID));
        assertThat(inserted.getValue().code()).isEqualTo("1BCS302");
        assertThat(inserted.getValue().expectedCoCount()).isEqualTo(6);
        assertThat(created.expectedCoCount()).isEqualTo(6);
        verify(audit).recordCreate(eq("courses"), eq(created.id()), any());
    }

    @Test
    void createRejectsInvalidCreditsAndInvalidCoCount() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);

        assertThatThrownBy(() -> service.create(
                DEPARTMENT_ID, "CS101", "Intro", new BigDecimal("-1.00"), null, 5))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("credits");

        assertThatThrownBy(() -> service.create(
                DEPARTMENT_ID, "CS101", "Intro", new BigDecimal("100.00"), null, 5))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("credits");

        assertThatThrownBy(() -> service.create(
                DEPARTMENT_ID, "CS101", "Intro", new BigDecimal("3.00"), null, 21))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("expectedCoCount");

        verifyNoInteractions(courses, audit);
    }

    @Test
    void createRejectsDuplicateCodeInSameDepartment() {
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(departments.findById(INSTITUTION_ID, DEPARTMENT_ID)).thenReturn(Optional.of(department()));
        when(courses.existsByCode(DEPARTMENT_ID, "1BCS302")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                DEPARTMENT_ID, "1bcs302", "OOPJ", new BigDecimal("4.00"), null, 5))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(audit);
    }

    @Test
    void getEnforcesCourseOrDepartmentReadScope() {
        UUID courseId = UUID.randomUUID();
        Course course = new Course(
                courseId, DEPARTMENT_ID, "1BCS302", "OOPJ",
                new BigDecimal("4.00"), "IPCC", 6, Instant.now(), Instant.now());
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(courses.findById(INSTITUTION_ID, courseId)).thenReturn(Optional.of(course));

        Course loaded = service.get(courseId);

        verify(authorization).requireAnyCourseRead(courseId, DEPARTMENT_ID);
        assertThat(loaded).isEqualTo(course);
    }

    @Test
    void updateModifiesOnlyProvidedFieldsAndAuditsBeforeAndAfter() {
        UUID courseId = UUID.randomUUID();
        Course before = new Course(
                courseId, DEPARTMENT_ID, "1BCS302", "OOPJ",
                new BigDecimal("4.00"), "IPCC", 5, Instant.now(), Instant.now());
        Course after = new Course(
                courseId, DEPARTMENT_ID, "1BCS302", "OOPJ Updated",
                new BigDecimal("4.00"), null, 6, before.createdAt(), Instant.now());

        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, courseId))
                .thenReturn(Optional.of(before))
                .thenReturn(Optional.of(after));

        Course updated = service.update(courseId, "  OOPJ Updated ", null, "", 6);

        verify(authorization).requireCourse(Permission.COURSE_UPDATE, courseId, DEPARTMENT_ID);
        ArgumentCaptor<Course> savedCaptor = ArgumentCaptor.forClass(Course.class);
        verify(courses).update(savedCaptor.capture(), eq(ACTOR_ID));
        assertThat(savedCaptor.getValue().title()).isEqualTo("OOPJ Updated");
        assertThat(savedCaptor.getValue().credits()).isEqualByComparingTo("4.00");
        assertThat(savedCaptor.getValue().courseType()).isNull();
        assertThat(savedCaptor.getValue().expectedCoCount()).isEqualTo(6);
        verify(audit).recordUpdate(eq("courses"), eq(courseId), any(), any(), eq(null));
        assertThat(updated).isEqualTo(after);
    }

    @Test
    void updateRejectsEmptyPatchPayload() {
        UUID courseId = UUID.randomUUID();
        Course before = new Course(
                courseId, DEPARTMENT_ID, "1BCS302", "OOPJ",
                new BigDecimal("4.00"), "IPCC", 5, Instant.now(), Instant.now());
        when(authorization.currentInstitutionId()).thenReturn(INSTITUTION_ID);
        when(authorization.currentUserId()).thenReturn(ACTOR_ID);
        when(courses.findById(INSTITUTION_ID, courseId)).thenReturn(Optional.of(before));

        assertThatThrownBy(() -> service.update(courseId, null, null, null, null))
                .isInstanceOf(ValidationException.class);

        verifyNoInteractions(audit);
    }

    private static Department department() {
        return new Department(
                DEPARTMENT_ID, INSTITUTION_ID, "Computer Science", "CSE",
                Instant.now(), Instant.now());
    }
}
