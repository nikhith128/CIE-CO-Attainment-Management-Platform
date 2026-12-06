package com.cie.attainment.auth;

import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.token.IssuedToken;
import java.util.List;

/**
 * The result of a successful credential sign-in.
 *
 * @param user   the authenticated account
 * @param grants active role grants at sign-in time
 * @param token  the newly issued access token
 */
public record LoginResult(UserAccount user, List<UserRoleGrant> grants, IssuedToken token) {

    public LoginResult {
        grants = grants == null ? List.of() : List.copyOf(grants);
    }
}
