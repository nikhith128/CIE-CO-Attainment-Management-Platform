package com.cie.attainment.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationServiceTest {

    private static final UUID INST_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID NOTIF_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T04:00:00Z");

    private NotificationRepository repo;
    private AuthorizationService auth;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        repo = mock(NotificationRepository.class);
        auth = mock(AuthorizationService.class);
        when(auth.currentInstitutionId()).thenReturn(INST_ID);
        when(auth.currentUserId()).thenReturn(USER_ID);
        service = new NotificationService(repo, auth, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void markReadUpdatesUnreadNotificationForOwner() {
        Notification unread = new Notification(
                NOTIF_ID, INST_ID, USER_ID, "ACTION_PLAN_SUBMITTED", "Plan submitted",
                "CO2 plan submitted", "action_plans", UUID.randomUUID(), "k1", null, NOW, NOW);
        Notification read = new Notification(
                NOTIF_ID, INST_ID, USER_ID, "ACTION_PLAN_SUBMITTED", "Plan submitted",
                "CO2 plan submitted", "action_plans", unread.entityId(), "k1", NOW, NOW, NOW);

        when(repo.findByIdForUser(INST_ID, USER_ID, NOTIF_ID))
                .thenReturn(Optional.of(unread))
                .thenReturn(Optional.of(read));
        when(repo.markRead(INST_ID, USER_ID, NOTIF_ID, NOW)).thenReturn(1);

        Notification result = service.markRead(NOTIF_ID);
        assertThat(result.isRead()).isTrue();
        assertThat(result.readAt()).isEqualTo(NOW);
        verify(repo).markRead(INST_ID, USER_ID, NOTIF_ID, NOW);
    }

    @Test
    void markReadThrowsNotFoundWhenBelongingToAnotherUser() {
        when(repo.findByIdForUser(INST_ID, USER_ID, NOTIF_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.markRead(NOTIF_ID)).isInstanceOf(NotFoundException.class);
        verify(repo, never()).markRead(any(), any(), any(), any());
    }

    @Test
    void notifyUserValidatesTypeAndTitle() {
        assertThatThrownBy(() -> service.notifyUser(
                INST_ID, USER_ID, " ", "Title", null, null, null, null, USER_ID))
                .isInstanceOf(ValidationException.class);
        assertThat(service.notifyUser(null, USER_ID, "TYPE", "Title", null, null, null, null, USER_ID))
                .isEmpty();
    }

    @Test
    void markAllReadDelegatesToUserScopedRepository() {
        when(repo.markAllRead(INST_ID, USER_ID, NOW)).thenReturn(3);
        assertThat(service.markAllRead()).isEqualTo(3);
        verify(repo).markAllRead(eq(INST_ID), eq(USER_ID), eq(NOW));
    }
}
