package com.cie.attainment.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/**
 * Test-only transaction manager.
 *
 * <p>The test profile has no DataSource, so Spring Boot cannot create a real transaction manager.
 * Transactional beans still need one: startup bootstrap, sign-in and audit all run inside a
 * transaction boundary. This manager tracks nesting per thread and implements suspend/resume so
 * propagation rules (including {@code MANDATORY} and {@code REQUIRES_NEW}) behave as expected, but
 * it persists and isolates nothing. Real transaction and rollback behaviour is covered by the
 * Testcontainers integration profile, not here.</p>
 */
@Configuration
@Profile("test")
public class NoOpTransactionConfiguration {

    @Bean
    public PlatformTransactionManager transactionManager() {
        return new NoOpTransactionManager();
    }

    static final class NoOpTransactionManager extends AbstractPlatformTransactionManager {

        private final ThreadLocal<Object> current = new ThreadLocal<>();

        @Override
        protected Object doGetTransaction() {
            Object transaction = current.get();
            return transaction == null ? new Object() : transaction;
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return current.get() != null;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            current.set(transaction);
        }

        @Override
        protected Object doSuspend(Object transaction) {
            Object suspended = current.get();
            current.remove();
            return suspended;
        }

        @Override
        protected void doResume(Object transaction, Object suspendedResources) {
            if (suspendedResources != null) {
                current.set(suspendedResources);
            }
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            // Nothing to persist: repositories are mocked or no-ops in this profile.
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            // Nothing to roll back.
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            current.remove();
        }
    }
}
