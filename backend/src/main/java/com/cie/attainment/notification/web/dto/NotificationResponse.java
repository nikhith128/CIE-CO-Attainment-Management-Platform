package com.cie.attainment.notification.web.dto;

import com.cie.attainment.notification.Notification;
import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        String entityType,
        UUID entityId,
        boolean read,
        Instant readAt,
        Instant createdAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.id(),
                n.type(),
                n.title(),
                n.body(),
                n.entityType(),
                n.entityId(),
                n.isRead(),
                n.readAt(),
                n.createdAt());
    }
}
