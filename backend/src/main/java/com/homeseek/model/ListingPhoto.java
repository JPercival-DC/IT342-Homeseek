package com.homeseek.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "listing_photos")
public class ListingPhoto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "photo_id")
    public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "listing_id")
    public Listing listing;
    public String publicId;
    public String imageUrl;
    @Column(name = "is_cover") public boolean cover;
    public LocalDateTime uploadedAt;
}
