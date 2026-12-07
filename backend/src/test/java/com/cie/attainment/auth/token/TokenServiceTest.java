package com.cie.attainment.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cie.attainment.auth.config.JwtConfig;
import com.cie.attainment.auth.config.JwtProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class TokenServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef0123456789";
    private static final String ISSUER = "cie-attainment-test";
    // Anchored to the real clock so the token never expires, but truncated to whole seconds because
    // JWT numeric dates have second precision.
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private TokenService tokenService;
    private JwtProperties properties;

    @BeforeEach
    void setUp() {
        properties = new JwtProperties(SECRET, Duration.ofMinutes(60), ISSUER);
        JwtConfig config = new JwtConfig();
        tokenService = new TokenService(
                config.jwtEncoder(properties), config.jwtDecoder(properties), properties, CLOCK);
    }

    @Test
    void issuesATokenWithTheExpectedClaims() {
        UUID userId = UUID.randomUUID();
        UUID institutionId = UUID.randomUUID();

        IssuedToken issued = tokenService.issue(userId, institutionId);
        Jwt decoded = tokenService.decode(issued.value());

        assertThat(decoded.getSubject()).isEqualTo(userId.toString());
        assertThat(decoded.getId()).isEqualTo(issued.tokenId().toString());
        assertThat(decoded.getClaimAsString("inst")).isEqualTo(institutionId.toString());
        assertThat(decoded.getClaimAsString("iss")).isEqualTo(ISSUER);
        assertThat(issued.expiresAt()).isEqualTo(NOW.plus(properties.ttl()));
        assertThat(decoded.getExpiresAt()).isEqualTo(issued.expiresAt());
    }

    @Test
    void rejectsATamperedSignature() {
        IssuedToken issued = tokenService.issue(UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> tokenService.decode(issued.value() + "x"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsATokenFromAnotherIssuer() {
        IssuedToken issued = tokenService.issue(UUID.randomUUID(), UUID.randomUUID());
        JwtProperties otherIssuer =
                new JwtProperties(SECRET, Duration.ofMinutes(60), "another-issuer");
        JwtConfig config = new JwtConfig();
        TokenService strict = new TokenService(
                config.jwtEncoder(otherIssuer), config.jwtDecoder(otherIssuer), otherIssuer, CLOCK);

        assertThatThrownBy(() -> strict.decode(issued.value()))
                .isInstanceOf(JwtException.class);
    }
}
