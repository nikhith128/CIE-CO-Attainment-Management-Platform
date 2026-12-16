package com.cie.attainment.calculation;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.calculation.engine.CalculationEngine;
import com.cie.attainment.calculation.engine.CalculationInput;
import com.cie.attainment.calculation.engine.CalculationPolicy;
import com.cie.attainment.calculation.engine.CalculationPolicy.CoAverageBlankRuleType;
import com.cie.attainment.calculation.engine.CalculationPolicy.MarkInclusionRuleType;
import com.cie.attainment.calculation.engine.CalculationResult;
import com.cie.attainment.calculation.engine.DefaultCalculationEngine;
import com.cie.attainment.common.error.ConflictException;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.configuration.CalculationPolicyRepository;
import com.cie.attainment.configuration.CalculationPolicyVersion;
import com.cie.attainment.configuration.MarkInclusionRule;
import com.cie.attainment.configuration.PolicyRoundingMode;
import com.cie.attainment.configuration.PolicyStatus;
import com.cie.attainment.course.Course;
import com.cie.attainment.course.CourseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalculationPolicyPreviewService {

    private final CalculationPolicyRepository policies;
    private final AuthorizationService authorization;
    private final CalculationInputLoader inputLoader;
    private final CalculationResultRepository results;
    private final CourseRepository courses;
    private final CalculationEngine engine = new DefaultCalculationEngine();

    public CalculationPolicyPreviewService(
            CalculationPolicyRepository policies,
            AuthorizationService authorization,
            CalculationInputLoader inputLoader,
            CalculationResultRepository results,
            CourseRepository courses) {
        this.policies = policies;
        this.authorization = authorization;
        this.inputLoader = inputLoader;
        this.results = results;
        this.courses = courses;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> preview(UUID policyId, UUID courseId) {
        UUID institutionId = authorization.currentInstitutionId();
        Course course = courses.findById(institutionId, courseId)
                .orElseThrow(() -> new NotFoundException("Course", courseId));
        authorization.requireCourse(Permission.CALCULATION_RUN, course.id(), course.departmentId());

        CalculationPolicyVersion version = policies.findById(institutionId, policyId)
                .orElseThrow(() -> new NotFoundException("Calculation policy", policyId));
        CourseContext ctx = results.findCourseContext(course.id())
                .orElseThrow(() -> new NotFoundException("Course", course.id()));
        if (!institutionId.equals(ctx.institutionId())) {
            throw new NotFoundException("Course", courseId);
        }
        if (version.status() != PolicyStatus.APPROVED) {
            throw new ConflictException("Impact preview requires an APPROVED policy version.");
        }

        CalculationInput input = inputLoader.load(course.id(), institutionId);
        CalculationResult calc = engine.calculate(input, CalculationPolicyMapper.toEnginePolicy(version));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("policyVersionId", version.id());
        body.put("courseId", course.id());
        body.put("inputHash", calc.inputHash());
        body.put("studentCount", input.students().size());
        body.put("coCount", calc.coAttainments().size());
        body.put("averages", calc.averages());
        body.put("coAttainments", calc.coAttainments());
        body.put("note", "Preview only; no run or result rows were persisted.");
        return body;
    }
}
