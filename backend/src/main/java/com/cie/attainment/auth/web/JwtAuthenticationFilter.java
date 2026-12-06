package com.cie.attainment.auth.web;

import com.cie.attainment.auth.CurrentUserService;
import com.cie.attainment.auth.identity.AuthenticatedUser;
import com.cie.attainment.auth.permission.Permission;
import com.cie.attainment.auth.permission.RolePermissionCatalog;
import com.cie.attainment.auth.token.JwtPrincipal;
import com.cie.attainment.auth.token.RevokedTokenRepository;
import com.cie.attainment.auth.token.TokenService;
import com.cie.attainment.common.error.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates a Bearer access token inside the Spring Security chain.
 *
 * <p>The filter never writes a response. If the header is absent, the token is malformed, expired or
 * revoked, or the token's user is no longer active, the request simply continues unauthenticated.
 * Protected endpoints then fail at the entry point with the standard {@code 401} envelope, while
 * public endpoints (login, health, API docs) keep working even if a stale token is attached.</p>
 *
 * <p>Roles come from the database on every request, so the token carries no authority of its own.</p>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String BEARER_PREFIX = "Bearer ";

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final TokenService tokenService;
    private final CurrentUserService currentUserService;
    private final RevokedTokenRepository revocations;

    public JwtAuthenticationFilter(
            TokenService tokenService,
            CurrentUserService currentUserService,
            RevokedTokenRepository revocations) {
        this.tokenService = tokenService;
        this.currentUserService = currentUserService;
        this.revocations = revocations;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            authenticate(request);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request) {
        String token = bearerToken(request);
        if (token == null) {
            return;
        }

        Jwt jwt;
        try {
            jwt = tokenService.decode(token);
        } catch (JwtException | IllegalArgumentException exception) {
            log.debug("Rejected an unverifiable access token");
            return;
        }

        UUID userId = parseUuid(jwt.getSubject());
        UUID tokenId = parseUuid(jwt.getId());
        if (userId == null || tokenId == null || jwt.getExpiresAt() == null) {
            log.debug("Rejected an access token without the required claims");
            return;
        }

        if (revocations.existsByJti(tokenId)) {
            log.debug("Rejected a revoked access token");
            return;
        }

        AuthenticatedUser authenticated;
        try {
            authenticated = currentUserService.load(userId);
        } catch (ApiException exception) {
            log.debug("Rejected a token whose user is not active");
            return;
        }

        Set<Permission> permissions =
                RolePermissionCatalog.effectivePermissions(authenticated.grants());
        JwtPrincipal principal = new JwtPrincipal(
                userId,
                authenticated.user().institutionId(),
                tokenId,
                jwt.getExpiresAt(),
                authenticated.grants(),
                permissions);

        List<GrantedAuthority> authorities = new ArrayList<>();
        authenticated.roleCodes().forEach(role ->
                authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
        principal.permissionCodes().forEach(code ->
                authorities.add(new SimpleGrantedAuthority(code)));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
