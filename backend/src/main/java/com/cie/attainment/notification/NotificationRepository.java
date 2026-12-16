package com.cie.attainment.notification;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationRepository {

    Page<Notification> findPageByUser(UUID institutionId, UUID userId, boolean unreadOnly, Pageable pageable);

    long countUnread(UUID institutionId, UUID userId);

    Optional<Notification> findByIdForUser(UUID institutionId, UUID userId, UUID id);

    int markRead(UUID institutionId, UUID userId, UUID id, Instant readAt);

    int markAllRead(UUID institutionId, UUID userId, Instant readAt);

    Optional<UUID> insert(Notification notification, UUID actorId);
}
