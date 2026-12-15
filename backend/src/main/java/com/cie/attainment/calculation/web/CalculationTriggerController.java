package com.cie.attainment.calculation.web;

import com.cie.attainment.calculation.CalculationTriggerReason;
import com.cie.attainment.calculation.CalculationTriggerService;
import com.cie.attainment.calculation.web.dto.CalculationRunResponse;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/courses/{courseId}/calculations", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Calculations", description = "Trigger and inspect calculation runs")
public class CalculationTriggerController {

    private final CalculationTriggerService triggerService;

    public CalculationTriggerController(CalculationTriggerService triggerService) {
        this.triggerService = triggerService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('calculation:run:course')")
    @Operation(summary = "Trigger a calculation run for a course")
    public ApiResponse<CalculationRunResponse> trigger(
            @PathVariable UUID courseId,
            @RequestParam(required = false) CalculationTriggerReason reason) {
        return ApiResponse.of(CalculationRunResponse.from(triggerService.trigger(courseId, reason)));
    }
}
