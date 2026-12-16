package com.cie.attainment.survey.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.survey.SurveyService;
import com.cie.attainment.survey.SurveyService.AnswerInput;
import com.cie.attainment.survey.SurveyService.CreateSurveyCommand;
import com.cie.attainment.survey.SurveyService.MySurveyResponse;
import com.cie.attainment.survey.SurveyService.QuestionInput;
import com.cie.attainment.survey.SurveyService.SurveyAnalytics;
import com.cie.attainment.survey.SurveyService.UpdateSurveyCommand;
import com.cie.attainment.survey.web.dto.CreateSurveyRequest;
import com.cie.attainment.survey.web.dto.PublishSurveyRequest;
import com.cie.attainment.survey.web.dto.SubmitSurveyRequest;
import com.cie.attainment.survey.web.dto.SurveyQuestionRequest;
import com.cie.attainment.survey.web.dto.SurveyResponse;
import com.cie.attainment.survey.web.dto.UpdateSurveyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Surveys", description = "Course End Survey (CES) lifecycle, submissions, and distribution analytics")
public class SurveyController {

    private final SurveyService surveys;

    public SurveyController(SurveyService surveys) {
        this.surveys = surveys;
    }

    @GetMapping("/api/survey-templates")
    @PreAuthorize("hasAuthority('config:read')")
    @Operation(summary = "List institution and default survey templates")
    public ApiResponse<List<SurveyResponse>> listTemplates() {
        return ApiResponse.of(surveys.listTemplates().stream().map(SurveyResponse::from).toList());
    }

    @GetMapping("/api/courses/{courseId}/surveys")
    @PreAuthorize("hasAnyAuthority('survey:read:course','course:read:department')")
    @Operation(summary = "List surveys for a course")
    public ApiResponse<List<SurveyResponse>> listByCourse(@PathVariable UUID courseId) {
        return ApiResponse.of(surveys.listByCourse(courseId).stream().map(SurveyResponse::from).toList());
    }

    @PostMapping(path = "/api/courses/{courseId}/surveys", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('survey:manage:course')")
    @Operation(summary = "Create a draft survey for a course")
    public ResponseEntity<ApiResponse<SurveyResponse>> create(
            @PathVariable UUID courseId,
            @Valid @RequestBody CreateSurveyRequest request) {

        var created = surveys.createForCourse(
                courseId,
                new CreateSurveyCommand(
                        request.parentTemplateId(),
                        request.academicYearId(),
                        request.semesterId(),
                        request.sectionId(),
                        request.name(),
                        request.description(),
                        request.anonymityMode(),
                        request.ratingScale(),
                        request.opensAt(),
                        request.closesAt(),
                        mapQuestions(request.questions())));
        return ResponseEntity.created(URI.create("/api/surveys/" + created.template().id()))
                .body(ApiResponse.of(SurveyResponse.from(created)));
    }

    @GetMapping("/api/surveys/{surveyId}")
    @PreAuthorize("hasAnyAuthority('survey:read:course','course:read:department','survey:respond:self','config:read')")
    @Operation(summary = "Get survey definition and questions")
    public ApiResponse<SurveyResponse> get(@PathVariable UUID surveyId) {
        return ApiResponse.of(SurveyResponse.from(surveys.get(surveyId)));
    }

    @PutMapping(path = "/api/surveys/{surveyId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('survey:manage:course')")
    @Operation(summary = "Update a draft survey")
    public ApiResponse<SurveyResponse> update(
            @PathVariable UUID surveyId,
            @Valid @RequestBody UpdateSurveyRequest request) {

        var updated = surveys.update(
                surveyId,
                new UpdateSurveyCommand(
                        request.name(),
                        request.description(),
                        request.anonymityMode(),
                        request.ratingScale(),
                        request.opensAt(),
                        request.closesAt(),
                        request.questions() == null ? null : mapQuestions(request.questions())));
        return ApiResponse.of(SurveyResponse.from(updated));
    }

    @PostMapping("/api/surveys/{surveyId}/publish")
    @PreAuthorize("hasAuthority('survey:manage:course')")
    @Operation(summary = "Publish a survey and open its response window")
    public ApiResponse<SurveyResponse> publish(
            @PathVariable UUID surveyId,
            @RequestBody(required = false) PublishSurveyRequest request) {

        return ApiResponse.of(SurveyResponse.from(surveys.publish(
                surveyId,
                request == null ? null : request.opensAt(),
                request == null ? null : request.closesAt())));
    }

    @PostMapping("/api/surveys/{surveyId}/close")
    @PreAuthorize("hasAuthority('survey:manage:course')")
    @Operation(summary = "Close a published survey")
    public ApiResponse<SurveyResponse> close(@PathVariable UUID surveyId) {
        return ApiResponse.of(SurveyResponse.from(surveys.close(surveyId)));
    }

    @PostMapping(path = "/api/surveys/{surveyId}/responses", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('survey:respond:self')")
    @Operation(summary = "Submit an enrolled student's survey response")
    public ApiResponse<MySurveyResponse> submitResponse(
            @PathVariable UUID surveyId,
            @Valid @RequestBody SubmitSurveyRequest request) {

        List<AnswerInput> answers = request.answers().stream()
                .map(a -> new AnswerInput(a.questionId(), a.ratingValue(), a.textValue(), a.choiceValue()))
                .toList();
        return ApiResponse.of(surveys.submitResponse(surveyId, answers));
    }

    @GetMapping("/api/surveys/{surveyId}/responses/me")
    @PreAuthorize("hasAuthority('survey:respond:self')")
    @Operation(summary = "Check own submission status (and answers when NAMED)")
    public ApiResponse<MySurveyResponse> myResponse(@PathVariable UUID surveyId) {
        return ApiResponse.of(surveys.getMyResponse(surveyId));
    }

    @GetMapping("/api/surveys/{surveyId}/analytics")
    @PreAuthorize("hasAnyAuthority('survey:read:course','course:read:department')")
    @Operation(summary = "Get raw survey rating distributions (indirect attainment calculation pending OQs)")
    public ApiResponse<SurveyAnalytics> analytics(@PathVariable UUID surveyId) {
        return ApiResponse.of(surveys.getAnalytics(surveyId));
    }

    private static List<QuestionInput> mapQuestions(List<SurveyQuestionRequest> requests) {
        if (requests == null) {
            return List.of();
        }
        return requests.stream()
                .map(q -> new QuestionInput(
                        q.sequenceNo(),
                        q.questionText(),
                        q.questionType(),
                        q.courseOutcomeId(),
                        q.options(),
                        q.required() == null || q.required(),
                        q.countedRatingValues(),
                        q.includeInAttainment() == null || q.includeInAttainment()))
                .toList();
    }
}
