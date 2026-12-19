package com.digiyak.campus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * JPA entity for {@code campus.campus_landmarks} (hubs, markets, hostels, lecture halls, gates, food courts).
 */
@Entity
@Table(name = "campus_landmarks", schema = "campus")
public class CampusLandmark {

    @Id
    private UUID id;

    @Column(name = "campus_id", nullable = false)
    private UUID campusId;

    @Column(name = "zone_id", nullable = false)
    private UUID zoneId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 32)
    private String category;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "instructions_hint", length = 255)
    private String instructionsHint;

    @Column(nullable = false)
    private boolean active;

    protected CampusLandmark() {
    }

    public CampusLandmark(
            UUID campusId,
            UUID zoneId,
            String name,
            String category,
            BigDecimal latitude,
            BigDecimal longitude,
            String instructionsHint
    ) {
        this.id = UUID.randomUUID();
        this.campusId = campusId;
        this.zoneId = zoneId;
        this.name = name.trim();
        this.category = category.trim().toUpperCase();
        this.latitude = latitude;
        this.longitude = longitude;
        this.instructionsHint = instructionsHint;
        this.active = true;
    }

    public UUID getId() { return id; }
    public UUID getCampusId() { return campusId; }
    public UUID getZoneId() { return zoneId; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public String getInstructionsHint() { return instructionsHint; }
    public boolean isActive() { return active; }
}
