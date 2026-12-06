package com.cie.attainment.auth;

import com.cie.attainment.auth.identity.AuthenticatedUser;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserAccountRepository;
import com.cie.attainment.auth.identity.UserRoleGrantRepository;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.UnauthorizedException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the authenticated user for the current request.
 *
 * <p>Account state and grants are read from the database every time, so disabling an account,
 * locking it or revoking a role takes effect on the next request even though the JWT is still
 * cryptographically valid.</p>
 */
@Service
public class CurrentUserService {

    static final String SESSION_INVALID = "The session is invalid or has expired.";

    private final UserAccountRepository users;
    private final UserRoleGrantRepository userRoles;

    public CurrentUserService(UserAccountRepository users, UserRoleGrantRepository userRoles) {
        this.users = users;
        this.userRoles = userRoles;
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser load(UUID userId) {
        UserAccount user = users.findById(userId)
                .filter(UserAccount::isActive)
                .orElseThrow(CurrentUserService::sessionInvalid);
        return new AuthenticatedUser(user, userRoles.findActiveGrants(userId));
    }

    public static UnauthorizedException sessionInvalid() {
        return new UnauthorizedException(ErrorCode.AUTH_SESSION_EXPIRED, SESSION_INVALID);
    }
}
