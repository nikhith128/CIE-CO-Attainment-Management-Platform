package com.cie.attainment.assessment.web;

import com.cie.attainment.assessment.Assessment;
import com.cie.attainment.assessment.AssessmentService;
import com.cie.attainment.assessment.AssessmentService.ChoiceGroupCommand;
import com.cie.attainment.assessment.AssessmentService.CreateAssessmentCommand;
import com.cie.attainment.assessment.AssessmentService.QuestionCoMappingCommand;
import com.cie.attainment.assessment.AssessmentService.QuestionCommand;
import com.cie.attainment.assessment.AssessmentService.UpdateAssessmentCommand;
import com.cie.attainment.assessment.AssessmentStatus;
import com.cie.attainment.assessment.web.dto.AssessmentCoMappingsResponse;
import com.cie.attainment.assessment.web.dto.AssessmentDetailResponse;
import com.cie.attainment.assessment.web.dto.AssessmentQuestionResponse;
import com.cie.attainment.assessment.web.dto.AssessmentResponse;
import com.cie.attainment.assessment.web.dto.ChoiceGroupResponse;
import com.cie.attainment.assessment.web.dto.CreateAssessmentQuestionRequest;
import com.cie.attainment.assessment.web.dto.CreateAssessmentRequest;
import com.cie.attainment.assessment.web.dto.SaveChoiceGroupsRequest;
import com.cie.attainment.assessment.web.dto.SaveQuestionCoMappingsRequest;
import com.cie.attainment.assessment.web.dto.UnlockAssessmentRequest;
import com.cie.attainment.assessment.web.dto.UpdateAssessmentQuestionRequest;
import com.cie.attainment.assessment.web.dto.UpdateAssessmentRequest;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Assessment CRUD, choice groups, questions, CO mappings, and lifecycle transitions. */
@RestController
@Tag(name = "Assessments", description = "Assessment templates, assessments, questions and mappings")
public class AssessmentController {

    private static final Set<String> SORTABLE = Set.of(
            "id", "assessmentName", "assessmentType", "assessmentDate", "status", "createdAt", "updatedAt");

    private final AssessmentService assessments;
    private final ObjectMapper objectMapper;

    public AssessmentController(AssessmentService assessments, ObjectMapper objectMapper) {
        this.assessments = assessments;
        this.objectMapper = objectMapper;
    }

    @GetMapping(path = "/api/courses/{courseId}/assessments", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:read:course')")
    @Operation(summary = "List assessments for a course")
    public PageResponse<AssessmentResponse> listByCourse(
            @PathVariable UUID courseId,
            @RequestParam(required = false) UUID academicYearId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) UUID sectionId,
            @RequestParam(required = false) AssessmentStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {
        Pageable pageable = PageRequestFactory.create(
                page, size, sort, SORTABLE, Sort.by(Sort.Order.asc("createdAt")));
        return PageResponse.from(
                assessments
                        .listByCourse(courseId, academicYearId, semesterId, sectionId, status, pageable)
                        .map(a -> AssessmentResponse.from(a, objectMapper)));
    }

    @PostMapping(
            path = "/api/courses/{courseId}/assessments",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Create an assessment under a course (optionally from template configId)")
    public ApiResponse<AssessmentDetailResponse> create(
            @PathVariable UUID courseId, @Valid @RequestBody CreateAssessmentRequest request) {
        CreateAssessmentCommand cmd = new CreateAssessmentCommand(
                request.academicYearId(),
                request.semesterId(),
                request.sectionId(),
                request.configId(),
                request.parentAssessmentId(),
                request.assessmentType(),
                request.assessmentCategory(),
                request.assessmentName(),
                request.componentLabel(),
                request.assessmentDate(),
                request.maxMarks(),
                request.weightage(),
                request.choiceRule());
        return ApiResponse.of(AssessmentDetailResponse.from(assessments.create(courseId, cmd), objectMapper));
    }

    @GetMapping(path = "/api/assessments/{assessmentId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:read:course')")
    @Operation(summary = "Get full assessment structure including groups, questions, and CO mappings")
    public ApiResponse<AssessmentDetailResponse> detail(@PathVariable UUID assessmentId) {
        return ApiResponse.of(AssessmentDetailResponse.from(assessments.getDetail(assessmentId), objectMapper));
    }

    @PutMapping(
            path = "/api/assessments/{assessmentId}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Update a mutable assessment")
    public ApiResponse<AssessmentResponse> update(
            @PathVariable UUID assessmentId, @Valid @RequestBody UpdateAssessmentRequest request) {
        UpdateAssessmentCommand cmd = new UpdateAssessmentCommand(
                request.sectionId(),
                request.parentAssessmentId(),
                request.assessmentType(),
                request.assessmentCategory(),
                request.assessmentName(),
                request.componentLabel(),
                request.assessmentDate(),
                request.maxMarks(),
                request.weightage(),
                request.choiceRule());
        return ApiResponse.of(AssessmentResponse.from(assessments.update(assessmentId, cmd), objectMapper));
    }

    @DeleteMapping(path = "/api/assessments/{assessmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Soft-delete a DRAFT assessment with no marks")
    public void delete(@PathVariable UUID assessmentId) {
        assessments.deleteDraft(assessmentId);
    }

    @GetMapping(
            path = "/api/assessments/{assessmentId}/choice-groups",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:read:course')")
    @Operation(summary = "List choice groups of an assessment")
    public ApiResponse<List<ChoiceGroupResponse>> listChoiceGroups(@PathVariable UUID assessmentId) {
        return ApiResponse.of(
                assessments.listChoiceGroups(assessmentId).stream()
                        .map(g -> ChoiceGroupResponse.from(g, objectMapper))
                        .toList());
    }

    @PutMapping(
            path = "/api/assessments/{assessmentId}/choice-groups",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Save choice groups for an assessment")
    public ApiResponse<List<ChoiceGroupResponse>> saveChoiceGroups(
            @PathVariable UUID assessmentId, @Valid @RequestBody SaveChoiceGroupsRequest request) {
        List<ChoiceGroupCommand> commands = request.groups().stream()
                .map(g -> new ChoiceGroupCommand(
                        g.id(),
                        g.groupNo(),
                        g.groupName(),
                        g.selectionRule(),
                        g.pickCount(),
                        g.ruleDefinition(),
                        g.instructions()))
                .toList();
        return ApiResponse.of(
                assessments.saveChoiceGroups(assessmentId, commands).stream()
                        .map(g -> ChoiceGroupResponse.from(g, objectMapper))
                        .toList());
    }

    @GetMapping(
            path = "/api/assessments/{assessmentId}/questions",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:read:course')")
    @Operation(summary = "List questions of an assessment")
    public ApiResponse<List<AssessmentQuestionResponse>> listQuestions(@PathVariable UUID assessmentId) {
        return ApiResponse.of(
                assessments.listQuestions(assessmentId).stream()
                        .map(AssessmentQuestionResponse::from)
                        .toList());
    }

    @PostMapping(
            path = "/api/assessments/{assessmentId}/questions",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Add a question to an assessment")
    public ApiResponse<AssessmentQuestionResponse> addQuestion(
            @PathVariable UUID assessmentId,
            @Valid @RequestBody CreateAssessmentQuestionRequest request) {
        QuestionCommand cmd = new QuestionCommand(
                request.choiceGroupId(),
                request.optionKey(),
                request.sequenceNo(),
                request.questionLabel(),
                request.mainQuestionNo(),
                request.subLabel(),
                request.questionText(),
                request.maxMarks());
        return ApiResponse.of(AssessmentQuestionResponse.from(assessments.addQuestion(assessmentId, cmd)));
    }

    @PutMapping(
            path = "/api/assessments/{assessmentId}/questions/{questionId}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Update a question of an assessment")
    public ApiResponse<AssessmentQuestionResponse> updateQuestion(
            @PathVariable UUID assessmentId,
            @PathVariable UUID questionId,
            @Valid @RequestBody UpdateAssessmentQuestionRequest request) {
        QuestionCommand cmd = new QuestionCommand(
                request.choiceGroupId(),
                request.optionKey(),
                request.sequenceNo(),
                request.questionLabel(),
                request.mainQuestionNo(),
                request.subLabel(),
                request.questionText(),
                request.maxMarks());
        return ApiResponse.of(
                AssessmentQuestionResponse.from(assessments.updateQuestion(assessmentId, questionId, cmd)));
    }

    @DeleteMapping(path = "/api/assessments/{assessmentId}/questions/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Delete a question that has no recorded marks")
    public void deleteQuestion(@PathVariable UUID assessmentId, @PathVariable UUID questionId) {
        assessments.deleteQuestion(assessmentId, questionId);
    }

    @GetMapping(
            path = "/api/assessments/{assessmentId}/co-mappings",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:read:course')")
    @Operation(summary = "Read active question-to-CO mappings and coverage metrics")
    public ApiResponse<AssessmentCoMappingsResponse> getCoMappings(@PathVariable UUID assessmentId) {
        return ApiResponse.of(AssessmentCoMappingsResponse.from(assessments.getCoMappings(assessmentId)));
    }

    @PutMapping(
            path = "/api/assessments/{assessmentId}/co-mappings",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:manage:course')")
    @Operation(summary = "Versioned update of question-to-CO mappings")
    public ApiResponse<AssessmentCoMappingsResponse> saveCoMappings(
            @PathVariable UUID assessmentId,
            @Valid @RequestBody SaveQuestionCoMappingsRequest request) {
        List<QuestionCoMappingCommand> commands = request.mappings().stream()
                .map(m -> new QuestionCoMappingCommand(
                        m.questionId(), m.courseOutcomeId(), m.mappingWeight(), m.changeReason()))
                .toList();
        return ApiResponse.of(
                AssessmentCoMappingsResponse.from(assessments.saveCoMappings(assessmentId, commands)));
    }

    @PostMapping(
            path = "/api/assessments/{assessmentId}/publish",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:publish:course')")
    @Operation(summary = "Publish a DRAFT assessment")
    public ApiResponse<AssessmentResponse> publish(@PathVariable UUID assessmentId) {
        Assessment updated = assessments.publish(assessmentId);
        return ApiResponse.of(AssessmentResponse.from(updated, objectMapper));
    }

    @PostMapping(
            path = "/api/assessments/{assessmentId}/submit",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:submit:course')")
    @Operation(summary = "Submit a complete assessment for HOD/reviewer verification")
    public ApiResponse<AssessmentResponse> submit(@PathVariable UUID assessmentId) {
        Assessment updated = assessments.submit(assessmentId);
        return ApiResponse.of(AssessmentResponse.from(updated, objectMapper));
    }

    @PostMapping(
            path = "/api/assessments/{assessmentId}/lock",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('assessment:lock:course')")
    @Operation(summary = "Lock a complete assessment against further edits")
    public ApiResponse<AssessmentResponse> lock(@PathVariable UUID assessmentId) {
        Assessment updated = assessments.lock(assessmentId);
        return ApiResponse.of(AssessmentResponse.from(updated, objectMapper));
    }

    @PostMapping(
            path = "/api/assessments/{assessmentId}/unlock",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('marks:unlock:course', 'marks:unlock:institution')")
    @Operation(summary = "Audited unlock of a locked assessment with mandatory reason")
    public ApiResponse<AssessmentResponse> unlock(
            @PathVariable UUID assessmentId, @Valid @RequestBody UnlockAssessmentRequest request) {
        Assessment updated = assessments.unlock(assessmentId, request.reason());
        return ApiResponse.of(AssessmentResponse.from(updated, objectMapper));
    }
}
