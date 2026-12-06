package com.cie.attainment.auth.web;

import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.web.ApiErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Renders the documented error envelope for the two failures Spring Security produces outside MVC:
 * a missing/invalid session ({@code 401}) and an authenticated caller without permission
 * ({@code 403}).
 */
public class ApiSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ApiErrorWriter errorWriter;

    public ApiSecurityHandlers(ApiErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        errorWriter.write(
                response,
                request,
                ErrorCode.AUTH_SESSION_EXPIRED,
                "Authentication is required to access this resource.",
                java.util.List.of());
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException {
        errorWriter.write(
                response,
                request,
                ErrorCode.AUTH_FORBIDDEN,
                "You do not have permission to perform this action.",
                java.util.List.of());
    }
}
