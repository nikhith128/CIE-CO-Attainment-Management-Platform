package com.cie.attainment.notification.web;

import com.cie.attainment.common.web.ApiResponse;
import com.cie.attainment.common.web.PageRequestFactory;
import com.cie.attainment.common.web.PageResponse;
import com.cie.attainment.notification.NotificationService;
import com.cie.attainment.notification.web.dto.MarkAllReadResponse;
import com.cie.attainment.notification.web.dto.NotificationResponse;
import com.cie.attainment.notification.web.dto.UnreadCountResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/notifications", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Notifications", description = "Self-scoped in-app notifications")
public class NotificationController {

    private static final Set<String> SORTABLE = Set.of("id", "createdAt", "readAt");

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    @Operation(summary = "List authenticated user's notifications")
    public PageResponse<NotificationResponse> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) List<String> sort) {

        Pageable pageable = PageRequestFactory.create(
                page,
                size,
                sort,
                SORTABLE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return PageResponse.from(notifications.listOwn(unreadOnly, pageable).map(NotificationResponse::from));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Count authenticated user's unread notifications")
    public ApiResponse<UnreadCountResponse> unreadCount() {
        return ApiResponse.of(new UnreadCountResponse(notifications.unreadCount()));
    }

    @PostMapping("/{notificationId}/read")
    @Operation(summary = "Mark one notification as read")
    public ApiResponse<NotificationResponse> markRead(@PathVariable UUID notificationId) {
        return ApiResponse.of(NotificationResponse.from(notifications.markRead(notificationId)));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all unread notifications as read")
    public ApiResponse<MarkAllReadResponse> markAllRead() {
        return ApiResponse.of(new MarkAllReadResponse(notifications.markAllRead()));
    }
}
