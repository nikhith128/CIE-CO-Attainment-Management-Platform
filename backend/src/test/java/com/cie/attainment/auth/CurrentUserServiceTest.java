package com.cie.attainment.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.identity.AuthenticatedUser;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.UnauthorizedException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {

    @Mock
    private UserAccountRepository users;

    @Mock
    private UserRoleGrantRepository grants;

    @InjectMocks
    private CurrentUserService service;

    @Test
    void loadsAnActiveUserWithActiveGrants() {
        UUID userId = UUID.randomUUID();
        UserAccount user = user(userId, UserStatus.ACTIVE);
        UserRoleGrant grant = new UserRoleGrant(
                "COURSE_FACULTY", ScopeType.COURSE, null, UUID.randomUUID(), null);
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(grants.findActiveGrants(userId)).thenReturn(List.of(grant));

        AuthenticatedUser result = service.load(userId);

        assertThat(result.user()).isEqualTo(user);
        assertThat(result.grants()).containsExactly(grant);
        assertThat(result.roleCodes()).containsExactly("COURSE_FACULTY");
    }

    @Test
    void missingUserIsAnInvalidSession() {
        UUID userId = UUID.randomUUID();
        when(users.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.load(userId))
                .isInstanceOfSatisfying(UnauthorizedException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ErrorCode.AUTH_SESSION_EXPIRED));
    }

    @Test
    void inactiveOrLockedUserIsAnInvalidSession() {
        UUID userId = UUID.randomUUID();
        when(users.findById(userId)).thenReturn(Optional.of(user(userId, UserStatus.INACTIVE)));

        assertThatThrownBy(() -> service.load(userId))
                .isInstanceOf(UnauthorizedException.class);
    }

    private static UserAccount user(UUID id, UserStatus status) {
        return new UserAccount(
                id, UUID.randomUUID(), null, "A. Faculty", "faculty@example.edu",
                "hash", status, false, null, null);
    }
}
