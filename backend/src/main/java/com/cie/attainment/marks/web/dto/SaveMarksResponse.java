package com.cie.attainment.marks.web.dto;

import com.cie.attainment.marks.MarksService.SaveMarksResult;
import java.util.UUID;

/** Result summary returned after saving or patching marks. */
public record SaveMarksResponse(
        UUID assessmentId, int saved, long version, boolean calculationStale) {

    public static SaveMarksResponse from(SaveMarksResult result) {
        return new SaveMarksResponse(
                result.assessmentId(), result.saved(), result.version(), result.calculationStale());
    }
}
