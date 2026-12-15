package com.cie.attainment.course.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.course.CoPoMappingService;
import com.cie.attainment.course.CoPoMappingService.CoPoMappingCommand;
import com.cie.attainment.course.web.dto.CoPoMappingMatrixResponse;
import com.cie.attainment.course.web.dto.SaveCoPoMappingsRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Course-scoped CO-to-PO/PSO mapping endpoints exposed at the global mapping path. */
@RestController
@RequestMapping(path = "/api/co-po-mappings", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Courses", description = "Course catalogue, faculty assignment and outcomes")
public class CoPoMappingAliasController {

    private final CoPoMappingService coPoMappings;

    public CoPoMappingAliasController(CoPoMappingService coPoMappings) {
        this.coPoMappings = coPoMappings;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('mapping:read:course')")
    @Operation(summary = "Read the CO-to-PO/PSO mapping matrix for a course")
    public ApiResponse<CoPoMappingMatrixResponse> getMatrix(
            @RequestParam UUID courseId,
            @RequestParam(defaultValue = "false") boolean includeHistory) {
        return ApiResponse.of(CoPoMappingMatrixResponse.from(
                coPoMappings.getMatrix(courseId, includeHistory)));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('mapping:write:course')")
    @Operation(summary = "Update the versioned CO-to-PO/PSO mapping matrix for a course")
    public ApiResponse<CoPoMappingMatrixResponse> saveMatrix(
            @RequestParam UUID courseId,
            @Valid @RequestBody SaveCoPoMappingsRequest request) {
        List<CoPoMappingCommand> commands = request.mappings().stream()
                .map(m -> new CoPoMappingCommand(
                        m.courseOutcomeId(),
                        m.programOutcomeId(),
                        m.programSpecificOutcomeId(),
                        m.strength(),
                        m.changeReason()))
                .toList();
        return ApiResponse.of(CoPoMappingMatrixResponse.from(
                coPoMappings.saveMatrix(courseId, commands)));
    }
}
