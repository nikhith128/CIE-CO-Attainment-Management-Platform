package com.cie.attainment.marks.web.dto;

import com.cie.attainment.marks.AttendanceRecord;
import com.cie.attainment.marks.AttendanceService.AttendanceView;
import com.cie.attainment.marks.EntrySource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Response view of course attendance records with server-derived percentages. */
public record AttendanceResponse(
        UUID courseId,
        UUID academicYearId,
        UUID semesterId,
        UUID assessmentId,
        long version,
        List<AttendanceItem> records,
        boolean calculationStale) {

    public record AttendanceItem(
            UUID id,
            UUID studentId,
            String usn,
            String fullName,
            int classesConducted,
            int classesAttended,
            BigDecimal attendancePercent,
            EntrySource entrySource,
            Instant updatedAt) {

        public static AttendanceItem from(AttendanceRecord r) {
            return new AttendanceItem(
                    r.id(),
                    r.studentId(),
                    r.usn(),
                    r.fullName(),
                    r.conductedClasses(),
                    r.attendedClasses(),
                    r.attendancePercent(),
                    r.entrySource(),
                    r.updatedAt());
        }
    }

    public static AttendanceResponse from(AttendanceView view) {
        return new AttendanceResponse(
                view.courseId(),
                view.academicYearId(),
                view.semesterId(),
                view.assessmentId(),
                view.version(),
                view.records().stream().map(AttendanceItem::from).toList(),
                view.calculationStale());
    }
}
