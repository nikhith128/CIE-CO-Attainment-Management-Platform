package com.cie.attainment.student;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code enrollments}. */
public interface EnrollmentRepository {

    Page<CourseEnrollment> findCourseRoster(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            EnrollmentStatus status,
            Pageable pageable);

    Optional<CourseEnrollment> findById(UUID institutionId, UUID courseId, UUID enrollmentId);

    boolean existsEnrollment(UUID studentId, UUID courseId, UUID academicYearId, UUID semesterId);

    Set<UUID> findEnrolledStudentIds(UUID courseId, UUID academicYearId, UUID semesterId);

    void insert(
            UUID id,
            UUID studentId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            LocalDate enrollmentDate,
            EnrollmentStatus status,
            UUID actorId);

    void updateStatus(UUID enrollmentId, EnrollmentStatus status, UUID actorId);
}
