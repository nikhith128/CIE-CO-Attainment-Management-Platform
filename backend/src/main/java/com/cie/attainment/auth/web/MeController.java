package com.cie.attainment.auth.web;

import com.cie.attainment.auth.CurrentUserService;
import com.cie.attainment.auth.UserManagementService;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.web.dto.MeResponse;
import com.cie.attainment.auth.web.dto.UpdateProfileRequest;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The authenticated caller's identity, roles, scopes and self-service profile.
 *
 * <p>The account and grants are re-read from the database on every call, so a disabled account or
 * revoked grant is reflected immediately.</p>
 */
@RestController
@Tag(name = "Authentication", description = "Sign-in, sign-out, password flows and the current user")
public class MeController {

    private final CurrentUserService currentUserService;
    private final UserManagementService userManagementService;

    public MeController(
            CurrentUserService currentUserService,
            UserManagementService userManagementService) {
        this.currentUserService = currentUserService;
        this.userManagementService = userManagementService;
    }

    @GetMapping("/api/me")
    @Operation(summary = "Current user, role grants and scopes")
    public ApiResponse<MeResponse> me(@AuthenticationPrincipal JwtPrincipal principal) {
        return ApiResponse.of(MeResponse.from(currentUserService.load(principal.userId())));
    }

    @PatchMapping(
            path = "/api/me",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update the authenticated caller's profile name or phone")
    public ApiResponse<MeResponse> updateProfile(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        userManagementService.updateOwnProfile(request.fullName(), request.phone());
        return ApiResponse.of(MeResponse.from(currentUserService.load(principal.userId())));
    }
}
