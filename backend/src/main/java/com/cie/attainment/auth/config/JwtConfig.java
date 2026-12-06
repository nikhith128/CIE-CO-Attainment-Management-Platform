package com.cie.attainment.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * HS256 encoder/decoder beans.
 *
 * <p>The decoder validates the signature, the issuer and the time claims. Only HS256 is accepted, so
 * an {@code alg: none} or algorithm-confusion token is rejected before any claim is read.</p>
 */
@Configuration
public class JwtConfig {

    @Bean
    public JwtEncoder jwtEncoder(JwtProperties properties) {
        return new NimbusJwtEncoder(
                new com.nimbusds.jose.jwk.source.ImmutableSecret<>(properties.secretKey()));
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties properties) {
        var builder = NimbusJwtDecoder
                .withSecretKey(properties.secretKey())
                .macAlgorithm(MacAlgorithm.HS256);
        NimbusJwtDecoder decoder = builder.build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }
}
