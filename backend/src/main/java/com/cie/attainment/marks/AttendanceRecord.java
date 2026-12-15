package com.cie.attainment.marks;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Attendance count row from {@code attendance} (percentage derived server-side). */
public record AttendanceRecord(
        UUID id,
        UUID studentId,
        String usn,
        String fullName,
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID assessmentId,
        int attendedClasses,
        int conductedClasses,
        BigDecimal attendancePercent,
        EntrySource entrySource,
        UUID importJobId,
        Instant createdAt,
        Instant updatedAt) {
}
