package com.cie.attainment.marks;

import java.util.List;
import java.util.UUID;

/** Persistence for {@code student_marks}. */
public interface StudentMarkRepository {

    List<StudentMark> findByAssessmentId(UUID assessmentId);

    long currentRevision(UUID assessmentId);

    void upsert(StudentMark mark, UUID actorId);
}
