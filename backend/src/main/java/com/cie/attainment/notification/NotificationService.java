package com.cie.attainment.notification;

import com.cie.attainment.auth.permission.AuthorizationService;
import com.cie.attainment.common.error.NotFoundException;
import com.cie.attainment.common.error.ValidationException;
import com.cie.attainment.common.validation.TextNormalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Self-scoped notification queries, read-state updates, and internal dispatch helper. */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final AuthorizationService authorization;
    private final Clock clock;

    public NotificationService(
            NotificationRepository notifications,
            AuthorizationService authorization,
            Clock clock) {
        this.notifications = notifications;
        this.authorization = authorization;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<Notification> listOwn(boolean unreadOnly, Pageable pageable) {
        UUID institutionId = authorization.currentInstitutionId();
        UUID userId = authorization.currentUserId();
        return notifications.findPageByUser(institutionId, userId, unreadOnly, pageable);
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        UUID institutionId = authorization.currentInstitutionId();
        UUID userId = authorization.currentUserId();
        return notifications.countUnread(institutionId, userId);
    }

    @Transactional
    public Notification markRead(UUID notificationId) {
        if (notificationId == null) {
            throw new ValidationException("notificationId", "notificationId is required.");
        }
        UUID institutionId = authorization.currentInstitutionId();
        UUID userId = authorization.currentUserId();

        Notification existing = notifications.findByIdForUser(institutionId, userId, notificationId)
                .orElseThrow(() -> new NotFoundException("Notification", notificationId));
        if (existing.isRead()) {
            return existing;
        }
        notifications.markRead(institutionId, userId, notificationId, clock.instant());
        return notifications.findByIdForUser(institutionId, userId, notificationId)
                .orElseThrow(() -> new IllegalStateException("Notification missing after markRead"));
    }

    @Transactional
    public int markAllRead() {
        UUID institutionId = authorization.currentInstitutionId();
        UUID userId = authorization.currentUserId();
        return notifications.markAllRead(institutionId, userId, clock.instant());
    }

    /**
     * Dispatches an in-app notification for a user, deduplicating when {@code dedupeKey} is supplied.
     */
    @Transactional
    public Optional<UUID> notifyUser(
            UUID institutionId,
            UUID userId,
            String type,
            String title,
            String body,
            String entityType,
            UUID entityId,
            String dedupeKey,
            UUID actorId) {
        if (institutionId == null || userId == null) {
            return Optional.empty();
        }
        String cleanType = TextNormalizer.required(type, "type");
        String cleanTitle = TextNormalizer.required(title, "title");
        Instant now = clock.instant();
        Notification row = new Notification(
                UUID.randomUUID(),
                institutionId,
                userId,
                cleanType,
                cleanTitle,
                TextNormalizer.optional(body),
                TextNormalizer.optional(entityType),
                entityId,
                TextNormalizer.optional(dedupeKey),
                null,
                now,
                now);
        return notifications.insert(row, actorId);
    }
}
