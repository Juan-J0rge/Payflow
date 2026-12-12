package com.payflow.notifications.web.dto;

import com.payflow.notifications.domain.Notification;
import com.payflow.notifications.domain.NotificationType;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, NotificationType type, String title, String message, UUID referenceId,
                                   boolean read, Instant createdAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getReferenceId(),
                n.isRead(), n.getCreatedAt());
    }

    public record UnreadCount(long count) {
    }

    public record Updated(int updated) {
    }
}
