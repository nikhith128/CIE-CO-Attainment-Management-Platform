package com.cie.attainment.auth.web;

import com.cie.attainment.auth.CurrentUserService;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.web.dto.MeResponse;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The authenticated caller's identity, roles and scopes.
 *
 * <p>The account and grants are re-read from the database on every call, so a disabled account or
 * revoked grant is reflected immediately.</p>
 */
@RestController
@Tag(name = "Authentication", description = "Sign-in, sign-out and the current user")
public class MeController {

    private final CurrentUserService currentUserService;

    public MeController(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @GetMapping("/api/me")
    @Operation(summary = "Current user, role grants and scopes")
    public ApiResponse<MeResponse> me(@AuthenticationPrincipal JwtPrincipal principal) {
        return ApiResponse.of(MeResponse.from(currentUserService.load(principal.userId())));
    }
}
