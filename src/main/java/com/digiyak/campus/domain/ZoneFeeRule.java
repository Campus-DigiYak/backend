package com.digiyak.campus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * JPA entity for {@code campus.zone_fee_rules} (base fee and estimated travel time between two zones).
 */
@Entity
@Table(name = "zone_fee_rules", schema = "campus")
public class ZoneFeeRule {

    @Id
    private UUID id;

    @Column(name = "campus_id", nullable = false)
    private UUID campusId;

    @Column(name = "from_zone_id", nullable = false)
    private UUID fromZoneId;

    @Column(name = "to_zone_id", nullable = false)
    private UUID toZoneId;

    @Column(name = "delivery_fee_pesewas", nullable = false)
    private long deliveryFeePesewas;

    @Column(name = "estimated_walk_minutes", nullable = false)
    private int estimatedWalkMinutes;

    @Column(nullable = false)
    private boolean active;

    protected ZoneFeeRule() {
    }

    public ZoneFeeRule(
            UUID campusId,
            UUID fromZoneId,
            UUID toZoneId,
            long deliveryFeePesewas,
            int estimatedWalkMinutes
    ) {
        this.id = UUID.randomUUID();
        this.campusId = campusId;
        this.fromZoneId = fromZoneId;
        this.toZoneId = toZoneId;
        this.deliveryFeePesewas = deliveryFeePesewas;
        this.estimatedWalkMinutes = estimatedWalkMinutes;
        this.active = true;
    }

    public UUID getId() { return id; }
    public UUID getCampusId() { return campusId; }
    public UUID getFromZoneId() { return fromZoneId; }
    public UUID getToZoneId() { return toZoneId; }
    public long getDeliveryFeePesewas() { return deliveryFeePesewas; }
    public int getEstimatedWalkMinutes() { return estimatedWalkMinutes; }
    public boolean isActive() { return active; }
}
