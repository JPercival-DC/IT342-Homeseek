package com.homeseek.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notifications")
public class Notification {
    public enum EmailStatus { SENT, FAILED, NA }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "notification_id")
    public Long id;
    @Column(name = "user_id", nullable = false) public Long userId;
    public String type;
    public String content;
    @Column(name = "is_read") public boolean read;
    @Enumerated(EnumType.STRING) public EmailStatus emailStatus = EmailStatus.NA;
    public LocalDateTime createdAt;
}
