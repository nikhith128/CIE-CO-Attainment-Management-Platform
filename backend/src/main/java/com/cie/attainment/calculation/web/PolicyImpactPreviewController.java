package com.cie.attainment.calculation.web;

import com.cie.attainment.calculation.CalculationInputLoader;
import com.cie.attainment.calculation.CalculationResultRepository;
import com.cie.attainment.calculation.CourseContext;
import com.cie.attainment.calculation.engine.CalculationEngine;
import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationPolicy;
import com.cie.attainment.calculation.engine.CalculationResult;
import com.cie.attainment.calculation.engine.DefaultCalculationEngine;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/calculation-policies/{policyId}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Calculations", description = "Policy impact preview")
public class PolicyImpactPreviewController {

    private final CalculationPolicyRepository policies;
    private final AuthorizationService authorization;
    private final CalculationInputLoader inputLoader;
    private final CalculationResultRepository results;
    private final CalculationEngine engine = new DefaultCalculationEngine();

    public PolicyImpactPreviewController(
            CalculationPolicyRepository policies,
            AuthorizationService authorization,
            CalculationInputLoader inputLoader,
            CalculationResultRepository results) {
        this.policies = policies;
        this.authorization = authorization;
        this.inputLoader = inputLoader;
        this.results = results;
    }

    @PostMapping("/impact-preview")
    @PreAuthorize("hasAuthority('calculation:run:institution')")
    @Operation(summary = "Preview impact of a policy against a course without persisting")
    public ApiResponse<Map<String, Object>> preview(
            @PathVariable UUID policyId,
            @RequestParam UUID courseId) {
        UUID institutionId = authorization.currentInstitutionId();
        CalculationPolicyVersion version = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));
        CourseContext ctx = results.findCourseContext(courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        if (!institutionId.equals(ctx.institutionId())) {
            throw new NotFoundException("Course", courseId);
        }
        if (version.status() != PolicyStatus.APPROVED) {
            throw new ConflictException("Impact preview requires an APPROVED policy version.");
        }

        CalculationInput input = inputLoader.load(courseId, institutionId);
        CalculationResult calc = engine.calculate(input, toEnginePolicy(version));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("policyVersionId", version.id());
        body.put("courseId", courseId);
        body.put("inputHash", calc.inputHash());
        body.put("studentCount", input.students().size());
        body.put("coCount", calc.coAttainments().size());
        body.put("averages", calc.averages());
        body.put("coAttainments", calc.coAttainments());
        body.put("note", "Preview only; no run or result rows were persisted.");
        return ApiResponse.of(body);
    }

    private CalculationPolicy toEnginePolicy(CalculationPolicyVersion v) {
        return new CalculationPolicy(
                v.id(), "v" + v.versionNo(),
                v.formativeWeight(), v.summativeWeight(), v.directWeight(), v.indirectWeight(),
                v.targetStudentScorePct(), v.thresholdLevel1(), v.thresholdLevel2(), v.thresholdLevel3(),
                v.roundingDecimals(), toRoundingMode(v.roundingMode()),
                toMissing(v.missingMarkRule()), toInclusion(v.absentMarkRule()), toInclusion(v.withheldMarkRule()),
                toInclusion(v.exemptMarkRule()),
                new CalculationPolicy.SummativeSourceConfig("SEE", "SEE", new BigDecimal("100"), true),
                CoAverageBlankRuleType.EXCLUDE_BLANK,
                true,
                null);
    }

    private RoundingMode toRoundingMode(PolicyRoundingMode mode) {
        if (mode == null) return RoundingMode.UP;
        return switch (mode) {
            case ROUNDUP -> RoundingMode.UP;
            case ROUND_HALF_UP -> RoundingMode.HALF_UP;
            case ROUND_HALF_EVEN -> RoundingMode.HALF_EVEN;
            case TRUNCATE -> RoundingMode.DOWN;
        };
    }

    private MarkInclusionRuleType toMissing(com.cie.attainment.configuration.MarkInclusionRule rule) {
        if (rule == null) return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
        if (rule == com.cie.attainment.configuration.MarkInclusionRule.COUNT_AS_ZERO) {
            return MarkInclusionRuleType.COUNT_AS_ZERO;
        }
        return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
    }

    private MarkInclusionRuleType toInclusion(com.cie.attainment.configuration.MarkInclusionRule rule) {
        if (rule == null) return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
        if (rule == com.cie.attainment.configuration.MarkInclusionRule.COUNT_AS_ZERO) {
            return MarkInclusionRuleType.COUNT_AS_ZERO;
        }
        return MarkInclusionRuleType.EXCLUDE_FROM_DENOMINATOR;
    }
}



