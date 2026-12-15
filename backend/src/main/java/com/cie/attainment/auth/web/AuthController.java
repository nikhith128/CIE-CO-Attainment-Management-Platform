package com.cie.attainment.auth.web;

import com.cie.attainment.auth.AuthenticationService;
import com.cie.attainment.auth.password.PasswordService;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.web.dto.ChangePasswordRequest;
import com.cie.attainment.auth.web.dto.LoginRequest;
import com.cie.attainment.auth.web.dto.LoginResponse;
import com.cie.attainment.auth.web.dto.PasswordResetConfirmRequest;
import com.cie.attainment.auth.web.dto.PasswordResetRequest;
import com.cie.attainment.common.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in, sign-out and password management.
 *
 * <p>{@code POST /api/auth/login} and the password-reset endpoints are the public authentication
 * routes. Errors use the shared envelope: invalid credentials are {@code 401
 * AUTH_INVALID_CREDENTIALS}, a locked account {@code 401 AUTH_ACCOUNT_LOCKED}, and a throttled
 * caller {@code 429 RATE_LIMITED}.</p>
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Sign-in, sign-out, password flows and the current user")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final PasswordService passwordService;

    public AuthController(
            AuthenticationService authenticationService,
            PasswordService passwordService) {
        this.authenticationService = authenticationService;
        this.passwordService = passwordService;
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

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change the authenticated caller's password")
    public void changePassword(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        passwordService.changePassword(
                principal == null ? null : principal.userId(),
                request.currentPassword(),
                request.newPassword());
    }

    @PostMapping("/password-reset/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request a password reset token")
    public ApiResponse<Map<String, Object>> requestPasswordReset(
            @Valid @RequestBody PasswordResetRequest request) {
        passwordService.requestReset(request.email());
        return ApiResponse.of(Map.of("accepted", true));
    }

    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Complete a password reset using a token")
    public void confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordService.confirmReset(request.token(), request.newPassword());
    }
}
