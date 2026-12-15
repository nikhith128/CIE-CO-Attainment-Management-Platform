package com.cie.attainment.assessment.web;

import com.cie.attainment.assessment.AssessmentTemplateService;
import com.cie.attainment.assessment.AssessmentTemplateService.CreateTemplateCommand;
import com.cie.attainment.assessment.web.dto.AssessmentTemplateResponse;
import com.cie.attainment.assessment.web.dto.CreateAssessmentTemplateRequest;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reusable assessment template endpoints ({@code docs/10} §6.3). */
@RestController
@RequestMapping(path = "/api/assessment-templates", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Assessments", description = "Assessment templates, assessments, questions and mappings")
public class AssessmentTemplateController {

    private static final Set<String> SORTABLE =
            Set.of("id", "configName", "assessmentType", "versionNo", "createdAt", "updatedAt");

    private final AssessmentTemplateService templates;
    private final ObjectMapper objectMapper;

    public AssessmentTemplateController(
            AssessmentTemplateService templates, ObjectMapper objectMapper) {
        this.templates = templates;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "List visible assessment templates")
    public PageResponse<AssessmentTemplateResponse> list(
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) String assessmentType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("configName")));
        return PageResponse.from(
                templates.list(courseId, assessmentType, pageable)
                        .map(t -> AssessmentTemplateResponse.from(t, objectMapper)));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('assessment:manage:course', 'config:manage:institution')")
    @Operation(summary = "Create a versioned assessment template")
    public ApiResponse<AssessmentTemplateResponse> create(
            @Valid @RequestBody CreateAssessmentTemplateRequest request) {
        CreateTemplateCommand command = new CreateTemplateCommand(
                request.courseId(),
                request.configName(),
                request.assessmentType(),
                request.assessmentCategory(),
                request.maxMarks(),
                request.weightage(),
                request.structure(),
                request.effectiveFrom());
        return ApiResponse.of(AssessmentTemplateResponse.from(templates.create(command), objectMapper));
    }
}
