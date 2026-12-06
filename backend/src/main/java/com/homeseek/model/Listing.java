package com.homeseek.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "listings")
public class Listing {
    public enum Status { PENDING, APPROVED, REJECTED, ARCHIVED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "listing_id")
    public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "owner_id")
    public User owner;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "verified_by")
    public User verifiedBy;
    public String title;
    public String description;
    public String address;
    public String barangay;
    public BigDecimal latitude;
    public BigDecimal longitude;
    public String houseRules;
    @Enumerated(EnumType.STRING) public Status status = Status.PENDING;
    public String rejectionReason;
    public LocalDateTime verifiedAt;
    public BigDecimal lowestRate;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;

    @OneToMany(mappedBy = "listing", cascade = CascadeType.ALL, orphanRemoval = true) @OrderBy("id")
    public List<Room> rooms = new ArrayList<>();
    @OneToMany(mappedBy = "listing", cascade = CascadeType.ALL, orphanRemoval = true) @OrderBy("id")
    public List<ListingPhoto> photos = new ArrayList<>();
    @ManyToMany @JoinTable(name = "listing_amenities", joinColumns = @JoinColumn(name = "listing_id"),
            inverseJoinColumns = @JoinColumn(name = "amenity_id"))
    public Set<Amenity> amenities = new HashSet<>();

    /** "Available" when at least one room is open (SRS FR-029), "Full" otherwise. */
    public boolean isAvailable() {
        return rooms.stream().anyMatch(Room::isOpen);
    }

    /** Keeps the cheapest-room column in step with the rooms (used for sorting and paging in SQL). */
    public void refreshLowestRate() {
        lowestRate = rooms.stream().map(r -> r.monthlyRate).min(BigDecimal::compareTo).orElse(null);
    }
}
