package com.cie.attainment.notification;

import java.time.Instant;
import java.util.UUID;

/** In-app notification persisted in {@code notifications} ({@code V16__notifications.sql}). */
public record Notification(
        UUID id,
        UUID institutionId,
        UUID userId,
        String type,
        String title,
        String body,
        String entityType,
        UUID entityId,
        String dedupeKey,
        Instant readAt,
        Instant createdAt,
        Instant updatedAt) {

    public boolean isRead() {
        return readAt != null;
    }
}
