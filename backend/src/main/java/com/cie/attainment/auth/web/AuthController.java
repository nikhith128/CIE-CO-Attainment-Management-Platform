package com.cie.attainment.auth.web;

import com.cie.attainment.auth.AuthenticationService;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.web.dto.LoginRequest;
import com.cie.attainment.auth.web.dto.LoginResponse;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in and sign-out.
 *
 * <p>{@code POST /api/auth/login} is the only public endpoint besides health and API docs. Errors
 * use the shared envelope: invalid credentials are {@code 401 AUTH_INVALID_CREDENTIALS}, a locked
 * account {@code 401 AUTH_ACCOUNT_LOCKED}, and a throttled caller {@code 429 RATE_LIMITED}.</p>
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Sign-in, sign-out and the current user")
public class AuthController {

    private final AuthenticationService authenticationService;

    public AuthController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with an email address and password")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.of(
                LoginResponse.from(authenticationService.login(request.username(), request.password())));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke the presented access token")
    public void logout(@AuthenticationPrincipal JwtPrincipal principal) {
        authenticationService.logout(principal);
    }
}
