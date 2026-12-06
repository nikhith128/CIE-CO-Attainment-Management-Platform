package com.cie.attainment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the CIE &amp; CO Attainment Management Platform backend.
 *
 * <p>The default Spring Security user is disabled on purpose. Authentication is provided by the
 * application's own user store and JWT filter chain (Member 1, Phase 1). Until that filter chain
 * is installed, protected endpoints return {@code 401 Unauthorized}.</p>
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class CieAttainmentApplication {

    public static void main(String[] args) {
        SpringApplication.run(CieAttainmentApplication.class, args);
    }
}
