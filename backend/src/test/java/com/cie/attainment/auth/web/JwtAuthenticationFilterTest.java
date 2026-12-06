package com.cie.attainment.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.CurrentUserService;
import com.cie.attainment.auth.identity.AuthenticatedUser;
import com.cie.attainment.auth.identity.ScopeType;
import com.cie.attainment.auth.identity.UserAccount;
import com.cie.attainment.auth.identity.UserRoleGrant;
import com.cie.attainment.auth.identity.UserStatus;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.common.error.ErrorCode;
import com.cie.attainment.common.error.UnauthorizedException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID INSTITUTION_ID = UUID.randomUUID();
    private static final UUID TOKEN_ID = UUID.randomUUID();

    @Mock
    private TokenService tokenService;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private RevokedTokenRepository revocations;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(tokenService, currentUserService, revocations);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requestWithoutABearerTokenStaysAnonymous() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
        verifyNoInteractions(tokenService);
    }

    @Test
    void malformedTokenStaysAnonymous() throws Exception {
        MockHttpServletRequest request = requestWithToken("not-a-jwt");
        when(tokenService.decode("not-a-jwt")).thenThrow(new JwtException("bad token"));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void revokedTokenStaysAnonymous() throws Exception {
        MockHttpServletRequest request = requestWithToken("token");
        when(tokenService.decode("token")).thenReturn(jwt());
        when(revocations.existsByJti(TOKEN_ID)).thenReturn(true);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void tokenForAnInactiveUserStaysAnonymous() throws Exception {
        MockHttpServletRequest request = requestWithToken("token");
        when(tokenService.decode("token")).thenReturn(jwt());
        when(revocations.existsByJti(TOKEN_ID)).thenReturn(false);
        when(currentUserService.load(USER_ID)).thenThrow(
                new UnauthorizedException(ErrorCode.AUTH_SESSION_EXPIRED, "invalid"));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void validTokenAuthenticatesTheUserWithDatabaseRoles() throws Exception {
        MockHttpServletRequest request = requestWithToken("token");
        UserRoleGrant grant = new UserRoleGrant(
                "SYSTEM_ADMIN", ScopeType.GLOBAL, null, null, null);
        UserAccount user = new UserAccount(
                USER_ID, INSTITUTION_ID, null, "S. Admin", "admin@example.edu",
                "hash", UserStatus.ACTIVE, false, null, null);
        when(tokenService.decode("token")).thenReturn(jwt());
        when(revocations.existsByJti(TOKEN_ID)).thenReturn(false);
        when(currentUserService.load(USER_ID))
                .thenReturn(new AuthenticatedUser(user, List.of(grant)));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isInstanceOfSatisfying(
                JwtPrincipal.class,
                principal -> {
                    assertThat(principal.userId()).isEqualTo(USER_ID);
                    assertThat(principal.institutionId()).isEqualTo(INSTITUTION_ID);
                    assertThat(principal.tokenId()).isEqualTo(TOKEN_ID);
                    assertThat(principal.roles()).containsExactly("SYSTEM_ADMIN");
                    assertThat(principal.permissionCodes()).contains("institution:manage");
                });
        assertThat(authentication.getAuthorities())
                .extracting(Object::toString)
                .contains("ROLE_SYSTEM_ADMIN", "institution:manage");
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void anExistingAuthenticationIsNotReplaced() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("existing", null, List.of()));

        filter.doFilter(requestWithToken("token"), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isEqualTo("existing");
        verify(tokenService, org.mockito.Mockito.never()).decode("token");
    }

    private static MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, JwtAuthenticationFilter.BEARER_PREFIX + token);
        return request;
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(USER_ID.toString())
                .claim("jti", TOKEN_ID.toString())
                .issuedAt(NOW)
                .expiresAt(NOW.plusSeconds(3600))
                .build();
    }
}
