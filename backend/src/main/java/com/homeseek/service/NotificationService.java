package com.homeseek.service;

import com.homeseek.dto.NotificationDtos.NotificationView;
import com.homeseek.exception.ApiException;
import com.homeseek.model.Notification;
import com.homeseek.model.User;
import com.homeseek.repository.NotificationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * In-app notifications (FR-047, FR-055, FR-057) with an email copy (FR-041, FR-056). The in-app row is saved in the
 * caller's transaction; the email goes out after that transaction commits so a slow or failing mail server never
 * blocks or rolls back the booking or message that caused it. Result is stored as SENT or FAILED.
 * ponytail: FAILED emails are not retried (FR-058); upgrade path is a scheduled job that re-sends FAILED rows.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final EmailService email;

    public NotificationService(NotificationRepository notifications, EmailService email) {
        this.notifications = notifications;
        this.email = email;
    }

    /** Creates the in-app notification and, if the recipient has an email, mails it after commit. */
    @Transactional
    public void notify(User to, String type, String content) {
        Notification n = new Notification();
        n.userId = to.getId();
        n.type = type;
        n.content = content.length() > 500 ? content.substring(0, 500) : content;
        n.createdAt = LocalDateTime.now();
        n.emailStatus = email.configured() ? Notification.EmailStatus.FAILED : Notification.EmailStatus.NA;
        notifications.save(n);
        if (!email.configured()) {
            return;
        }
        Runnable mail = () -> CompletableFuture.runAsync(() -> {
            try {
                email.send(to.getEmail(), "HomeSeek: " + type.replace('_', ' ').toLowerCase(), n.content);
                notifications.setEmailStatus(n.id, Notification.EmailStatus.SENT);
            } catch (RuntimeException e) {
                log.warn("Notification email {} failed: {}", n.id, e.getMessage());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { mail.run(); }
            });
        } else {
            mail.run();
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationView> list(Long userId) {
        return notifications.findTop50ByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(NotificationView::from).toList();
    }

    @Transactional(readOnly = true)
    public long unread(Long userId) {
        return notifications.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        Notification n = notifications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found"));
        n.read = true;
    }

    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId);
    }
}
