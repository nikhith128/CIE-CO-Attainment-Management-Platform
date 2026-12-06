package com.cie.attainment.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.common.error.ErrorCode;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DefaultIdempotencyServiceTest {

    private static final Duration TTL = Duration.ofHours(24);
    private static final String FINGERPRINT = "f".repeat(64);

    @Mock
    private IdempotencyRepository repository;

    private DefaultIdempotencyService service;
    private IdempotencyScope scope;

    @BeforeEach
    void setUp() {
        service = new DefaultIdempotencyService(
                repository, new IdempotencyProperties(TTL, java.util.List.of()));
        scope = new IdempotencyScope(
                UUID.randomUUID(), UUID.randomUUID(), "POST", "/api/courses", "key-1");
    }

    @Test
    void executesWhenTheKeyHasNeverBeenSeen() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(true);

        assertThat(service.begin(scope, FINGERPRINT)).isInstanceOf(IdempotencyDecision.Execute.class);
    }

    @Test
    void replaysACompletedIdenticalRequest() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.COMPLETED, false, 201, "{\"id\":1}")));

        IdempotencyDecision decision = service.begin(scope, FINGERPRINT);

        assertThat(decision).isInstanceOfSatisfying(IdempotencyDecision.Replay.class, replay -> {
            assertThat(replay.status()).isEqualTo(201);
            assertThat(replay.body()).isEqualTo("{\"id\":1}");
        });
    }

    @Test
    void defaultsToNoContentWhenACompletedResponseHasNoStatus() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.COMPLETED, false, null, null)));

        IdempotencyDecision decision = service.begin(scope, FINGERPRINT);

        assertThat(decision).isInstanceOfSatisfying(
                IdempotencyDecision.Replay.class, replay -> assertThat(replay.status()).isEqualTo(204));
    }

    @Test
    void rejectsTheSameKeyWithADifferentPayload() {
        when(repository.tryStart(scope, "other", TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.COMPLETED, false, 201, "{}")));

        IdempotencyDecision decision = service.begin(scope, "other");

        assertThat(decision).isInstanceOfSatisfying(
                IdempotencyDecision.Conflict.class,
                conflict -> assertThat(conflict.code()).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED));
    }

    @Test
    void rejectsARequestWhileTheSameKeyIsStillRunning() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.IN_PROGRESS, false, null, null)));

        IdempotencyDecision decision = service.begin(scope, FINGERPRINT);

        assertThat(decision).isInstanceOfSatisfying(
                IdempotencyDecision.Conflict.class,
                conflict -> assertThat(conflict.code()).isEqualTo(ErrorCode.CONFLICT));
    }

    @Test
    void retriesAnExpiredRecord() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.COMPLETED, true, 201, "{}")));
        when(repository.restart(scope, FINGERPRINT, TTL)).thenReturn(true);

        assertThat(service.begin(scope, FINGERPRINT)).isInstanceOf(IdempotencyDecision.Execute.class);
    }

    @Test
    void retriesAFailedRecord() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.FAILED, false, null, null)));
        when(repository.restart(scope, FINGERPRINT, TTL)).thenReturn(true);

        assertThat(service.begin(scope, FINGERPRINT)).isInstanceOf(IdempotencyDecision.Execute.class);
    }

    @Test
    void aLostRaceOnRestartReportsInProgress() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false);
        when(repository.find(scope)).thenReturn(Optional.of(stored(
                FINGERPRINT, IdempotencyStatus.FAILED, false, null, null)));
        when(repository.restart(scope, FINGERPRINT, TTL)).thenReturn(false);

        assertThat(service.begin(scope, FINGERPRINT)).isInstanceOfSatisfying(
                IdempotencyDecision.Conflict.class,
                conflict -> assertThat(conflict.code()).isEqualTo(ErrorCode.CONFLICT));
    }

    @Test
    void aVanishedRecordIsReservedAgainOrReportedAsAConflict() {
        when(repository.tryStart(scope, FINGERPRINT, TTL)).thenReturn(false, true);
        when(repository.find(scope)).thenReturn(Optional.empty());

        assertThat(service.begin(scope, FINGERPRINT)).isInstanceOf(IdempotencyDecision.Execute.class);
    }

    @Test
    void completesASuccessfulResult() {
        service.complete(scope, 201, "{\"id\":1}");

        verify(repository).complete(scope, 201, "{\"id\":1}");
        verify(repository, never()).fail(any());
    }

    @Test
    void aServerErrorIsStoredAsFailedSoTheClientMayRetry() {
        service.complete(scope, 500, null);

        verify(repository).fail(scope);
        verify(repository, never()).complete(any(), eq(500), any());
    }

    private static StoredIdempotentResponse stored(
            String fingerprint,
            IdempotencyStatus status,
            boolean expired,
            Integer responseStatus,
            String responseBody) {
        return new StoredIdempotentResponse(
                fingerprint, status, expired, responseStatus, responseBody);
    }
}
