package com.cie.attainment.auth.token;

import com.cie.attainment.auth.config.JwtProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

/**
 * Issues and verifies HS256 access tokens.
 *
 * <p>Claims: {@code iss}, {@code sub} (user id), {@code jti}, {@code iat}, {@code exp} and
 * {@code inst} (institution id). The token carries no roles or personal data; roles and account
 * state are read from the database on every request, so a revoked grant or disabled account takes
 * effect immediately. Signature, issuer and expiry are validated by the decoder.</p>
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final JwtProperties properties;
    private final Clock clock;

    public TokenService(
            JwtEncoder encoder, JwtDecoder decoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.decoder = decoder;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedToken issue(UUID userId, UUID institutionId) {
        // JWT numeric date claims are whole seconds; truncating here keeps the returned expiry and
        // the token's own `exp` identical, which logout relies on when it writes the revocation row.
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(properties.ttl());
        UUID tokenId = UUID.randomUUID();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .id(tokenId.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("inst", institutionId.toString())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        return new IssuedToken(value, tokenId, expiresAt);
    }

    /** Verifies the signature, issuer and expiry. Throws {@code JwtException} when invalid. */
    public Jwt decode(String token) {
        return decoder.decode(token);
    }
}
