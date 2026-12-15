package com.cie.attainment.assessment.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Audited unlock payload required to unlock a locked assessment. */
public record UnlockAssessmentRequest(@NotBlank @Size(max = 500) String reason) {
}
