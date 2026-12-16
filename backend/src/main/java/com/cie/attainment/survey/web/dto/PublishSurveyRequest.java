package com.cie.attainment.survey.web.dto;

import java.time.Instant;

public record PublishSurveyRequest(Instant opensAt, Instant closesAt) {
}
