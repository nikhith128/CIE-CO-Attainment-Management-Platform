package com.cie.attainment.config;

import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Bounded async task execution for long-running imports, calculations, and exports.
 * Tests run synchronously via {@code app.jobs.async-enabled=false}.
 */
@Configuration
@EnableAsync
public class AsyncJobsConfig {

    @Bean(name = "applicationTaskExecutor")
    public Executor applicationTaskExecutor(
            @Value("${app.jobs.async-enabled:true}") boolean asyncEnabled) {
        if (!asyncEnabled) {
            return new SyncTaskExecutor();
        }
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(64);
        executor.setThreadNamePrefix("cie-job-");
        executor.initialize();
        return executor;
    }
}
