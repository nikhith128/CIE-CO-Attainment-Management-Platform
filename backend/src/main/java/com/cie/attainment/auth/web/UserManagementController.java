package com.cie.attainment.auth.web;

import com.cie.attainment.auth.UserManagementService;
import com.cie.attainment.auth.UserManagementService.RoleAssignmentCommand;
import com.cie.attainment.auth.UserManagementService.UserWithGrants;
import com.cie.attainment.auth.identity.RoleCode;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.password.PasswordService;
import com.cie.attainment.auth.web.dto.CreateUserRequest;
import com.cie.attainment.auth.web.dto.ReplaceUserRolesRequest;
import com.cie.attainment.auth.web.dto.RoleGrantRequest;
import com.cie.attainment.auth.web.dto.UnlockUserRequest;
import com.cie.attainment.auth.web.dto.UpdateUserRequest;
import com.cie.attainment.auth.web.dto.UserResponse;
import com.cie.attainment.auth.web.dto.UserResponse.RoleGrantView;
import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** User and role-grant administration endpoints. */
@RestController
@RequestMapping(path = "/api/users", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Users", description = "User administration, role grants and account unlock")
public class UserManagementController {

    private static final Set<String> SORTABLE =
            Set.of("id", "fullName", "email", "status", "createdAt", "updatedAt");

    private final UserManagementService userManagement;
    private final PasswordService passwordService;

    public UserManagementController(
            UserManagementService userManagement,
            PasswordService passwordService) {
        this.userManagement = userManagement;
        this.passwordService = passwordService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "List users in the caller's institution")
    public PageResponse<UserResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.asc("fullName"), Sort.Order.asc("id")));
        return PageResponse.from(
                userManagement.list(search, role, departmentId, status, pageable)
                        .map(UserResponse::from));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Create a user and optional initial role grants")
    public ApiResponse<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        List<RoleAssignmentCommand> roles = request.roles() == null
                ? List.of()
                : request.roles().stream().map(RoleGrantRequest::toCommand).toList();
        UserWithGrants created = userManagement.create(
                request.fullName(),
                request.email(),
                request.departmentId(),
                request.phone(),
                request.status(),
                request.password(),
                roles);
        return ApiResponse.of(UserResponse.from(created));
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Get user details and active role grants")
    public ApiResponse<UserResponse> get(@PathVariable UUID userId) {
        return ApiResponse.of(UserResponse.from(userManagement.get(userId)));
    }

    @PatchMapping(path = "/{userId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Update user profile fields or status")
    public ApiResponse<UserResponse> update(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request) {

        UserWithGrants updated = userManagement.update(
                userId,
                request.fullName(),
                request.departmentId(),
                request.phone(),
                request.status());
        return ApiResponse.of(UserResponse.from(updated));
    }

    @PutMapping(path = "/{userId}/roles", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Replace active role and scope grants for a user")
    public ApiResponse<List<RoleGrantView>> replaceRoles(
            @PathVariable UUID userId,
            @Valid @RequestBody ReplaceUserRolesRequest request) {

        List<RoleAssignmentCommand> commands = request.roles().stream()
                .map(RoleGrantRequest::toCommand)
                .toList();
        List<RoleGrantView> updated = userManagement.replaceRoles(userId, commands).stream()
                .map(RoleGrantView::from)
                .toList();
        return ApiResponse.of(updated);
    }

    @PostMapping("/{userId}/unlock")
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Unlock a locked user account")
    public ApiResponse<UserResponse> unlock(
            @PathVariable UUID userId,
            @Valid @RequestBody(required = false) UnlockUserRequest request) {
        String reason = request == null ? null : request.reason();
        return ApiResponse.of(UserResponse.from(userManagement.unlock(userId, reason)));
    }

    @PostMapping("/{userId}/password-reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('user:manage:institution')")
    @Operation(summary = "Trigger a password reset for a user without exposing credentials")
    public ApiResponse<Map<String, Object>> triggerPasswordReset(@PathVariable UUID userId) {
        passwordService.adminTriggerReset(userId);
        return ApiResponse.of(Map.of("accepted", true));
    }
}
