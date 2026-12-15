package com.cie.attainment.marks.web.dto;

import com.cie.attainment.marks.EntrySource;
import com.cie.attainment.marks.MarkStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Bulk or partial marks save payload ({@code docs/10} §6.4). */
public record SaveMarksRequest(Long version, @NotNull @Valid List<MarkEntry> marks) {

    public record MarkEntry(
            @NotNull UUID studentId,
            @NotNull UUID questionId,
            BigDecimal obtainedMarks,
            MarkStatus status,
            EntrySource entrySource,
            @Size(max = 500) String remarks) {
    }
}
