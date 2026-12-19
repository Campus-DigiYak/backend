package com.digiyak.campus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * JPA entity for {@code campus.campus_zones} (logical service sub-areas used for zone validation and base fees).
 */
@Entity
@Table(name = "campus_zones", schema = "campus")
public class CampusZone {

    @Id
    private UUID id;

    @Column(name = "campus_id", nullable = false)
    private UUID campusId;

    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "base_fee_pesewas", nullable = false)
    private long baseFeePesewas;

    @Column(nullable = false)
    private boolean active;

    protected CampusZone() {
    }

    public CampusZone(UUID campusId, String code, String name, long baseFeePesewas) {
        this.id = UUID.randomUUID();
        this.campusId = campusId;
        this.code = code.trim().toUpperCase();
        this.name = name.trim();
        this.baseFeePesewas = baseFeePesewas;
        this.active = true;
    }

    public UUID getId() { return id; }
    public UUID getCampusId() { return campusId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public long getBaseFeePesewas() { return baseFeePesewas; }
    public boolean isActive() { return active; }
}
