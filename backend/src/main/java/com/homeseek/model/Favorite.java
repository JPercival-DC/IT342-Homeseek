package com.homeseek.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "favorites")
public class Favorite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "favorite_id")
    public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "tenant_id")
    public User tenant;
    @ManyToOne(optional = false) @JoinColumn(name = "listing_id")
    public Listing listing;
    public LocalDateTime createdAt;
}
