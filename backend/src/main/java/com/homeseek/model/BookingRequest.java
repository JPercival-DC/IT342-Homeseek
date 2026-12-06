package com.homeseek.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "booking_requests")
public class BookingRequest {
    public enum Status { PENDING, APPROVED, DECLINED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "booking_id")
    public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "tenant_id")
    public User tenant;
    @ManyToOne(optional = false) @JoinColumn(name = "room_id")
    public Room room;
    public LocalDate moveInDate;
    public String message;
    @Enumerated(EnumType.STRING) public Status status = Status.PENDING;
    public LocalDateTime createdAt;
    public LocalDateTime respondedAt;
}
