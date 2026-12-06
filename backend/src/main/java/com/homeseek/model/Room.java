package com.homeseek.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

// ponytail: the Increment 3 entities use public fields (JPA field access) instead of getter/setter boilerplate.
// They never leave the service layer (DTOs are returned). Upgrade path: private fields + accessors if logic moves in.
@Entity
@Table(name = "rooms")
public class Room {
    public enum Type { SINGLE, SHARED, BEDSPACE }
    public enum Availability { AVAILABLE, RESERVED, OCCUPIED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "room_id")
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "listing_id")
    public Listing listing;
    public String roomName;
    @Enumerated(EnumType.STRING) public Type roomType;
    public int capacity;
    public int slotsAvailable;
    public BigDecimal monthlyRate;
    @Enumerated(EnumType.STRING) public Availability availabilityStatus = Availability.AVAILABLE;
    public LocalDateTime statusUpdatedAt;

    /** Open for booking: status AVAILABLE and at least one slot (SRS FR-029). */
    public boolean isOpen() {
        return availabilityStatus == Availability.AVAILABLE && slotsAvailable > 0;
    }
}
