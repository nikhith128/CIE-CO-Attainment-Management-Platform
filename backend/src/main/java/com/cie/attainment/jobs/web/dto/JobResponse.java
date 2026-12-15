package com.cie.attainment.jobs.web.dto;

import com.cie.attainment.jobs.ImportJob;
import com.cie.attainment.jobs.ImportJobStatus;
import com.cie.attainment.jobs.ImportJobType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;

/** Job status response DTO. */
public record JobResponse(
        UUID jobId,
        UUID courseId,
        UUID uploadedBy,
        ImportJobType type,
        String fileName,
        String sheetName,
        ImportJobStatus status,
        int totalRows,
        int successfulRows,
        int warningRows,
        int failedRows,
        JsonNode errors,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt) {

    public static JobResponse from(ImportJob job, ObjectMapper objectMapper) {
        return new JobResponse(
                job.id(),
                job.courseId(),
                job.uploadedBy(),
                job.importType(),
                job.fileName(),
                job.sheetName(),
                job.status(),
                job.totalRows(),
                job.successfulRows(),
                job.warningRows(),
                job.failedRows(),
                parseJson(job.errorSummaryJson(), objectMapper),
                job.createdAt(),
                job.startedAt(),
                job.completedAt());
    }

    private static JsonNode parseJson(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException exception) {
            return objectMapper.getNodeFactory().textNode(json);
        }
    }
}
