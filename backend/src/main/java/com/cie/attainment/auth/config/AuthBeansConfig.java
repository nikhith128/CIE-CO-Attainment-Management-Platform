package com.cie.attainment.auth.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Beans that authentication needs but that are not properties.
 *
 * <p>BCrypt is used because ADR-001 A05 fixes {@code users.password_hash} to a BCrypt hash; the
 * algorithm remains {@code [PENDING]} in docs/08 and a future Argon2id migration needs a rehash path.
 * {@link Clock} is a bean so lockout and token-expiry tests can fix time.</p>
 */
@Configuration
public class AuthBeansConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
