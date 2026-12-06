package com.cie.attainment.course;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Persistence for {@code course_faculty}. No authorization or business rules live here. */
public interface CourseFacultyRepository {

    Page<CourseFacultyAssignment> findPage(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            Pageable pageable);

    Optional<CourseFacultyAssignment> findById(UUID institutionId, UUID id);

    List<CourseFacultyAssignment> findActiveForUser(
            UUID institutionId,
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId);

    boolean existsAssignment(
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId);

    void insert(
            UUID id,
            UUID courseId,
            UUID facultyUserId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            UUID actorId);

    void softDelete(UUID id, UUID actorId);
}
