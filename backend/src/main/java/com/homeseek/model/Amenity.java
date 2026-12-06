package com.homeseek.model;

import jakarta.persistence.*;

/** Reference data (seeded by migration V4). */
@Entity
@Table(name = "amenities")
public class Amenity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "amenity_id")
    public Long id;
    public String name;
}
