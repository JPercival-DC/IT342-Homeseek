package com.homeseek.dto;

import com.homeseek.model.Notification;
import java.time.LocalDateTime;

public final class NotificationDtos {

    private NotificationDtos() {}

    public record NotificationView(Long id, String type, String content, boolean read, Notification.EmailStatus emailStatus,
            LocalDateTime createdAt) {
        public static NotificationView from(Notification n) {
            return new NotificationView(n.id, n.type, n.content, n.read, n.emailStatus, n.createdAt);
        }
    }
}
