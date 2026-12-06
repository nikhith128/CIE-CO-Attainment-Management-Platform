package com.cie.attainment.auth.maintenance;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activates {@code @Scheduled} retention tasks only when enabled in configuration. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.retention", name = "enabled", havingValue = "true")
public class RetentionSchedulingConfig {
}
