package com.cie.attainment.marks.web.dto;

import com.cie.attainment.marks.EntrySource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Request payload to save student attendance counts ({@code docs/10} §6.4). */
public record SaveAttendanceRequest(
        @NotNull UUID academicYearId,
        @NotNull UUID semesterId,
        UUID assessmentId,
        Long version,
        @NotNull @Valid List<AttendanceRow> records) {

    public record AttendanceRow(
            @NotNull UUID studentId,
            @Min(0) int classesConducted,
            @Min(0) int classesAttended,
            EntrySource entrySource) {
    }
}
