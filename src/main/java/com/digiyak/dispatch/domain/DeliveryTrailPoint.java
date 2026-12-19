package com.digiyak.dispatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for {@code dispatch.delivery_trail_points} storing sampled GPS audit points.
 * The paired PostGIS {@code location GEOMETRY(Point, 4326)} column is written via SQL in {@code TrailPersistenceService}.
 */
@Entity
@Table(name = "delivery_trail_points", schema = "dispatch")
public class DeliveryTrailPoint {

    @Id
    private UUID id;

    @Column(name = "delivery_request_id", nullable = false)
    private UUID deliveryRequestId;

    @Column(name = "runner_user_id", nullable = false)
    private UUID runnerUserId;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected DeliveryTrailPoint() {
    }

    public DeliveryTrailPoint(
            UUID deliveryRequestId,
            UUID runnerUserId,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant recordedAt
    ) {
        this.id = UUID.randomUUID();
        this.deliveryRequestId = deliveryRequestId;
        this.runnerUserId = runnerUserId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.recordedAt = recordedAt != null ? recordedAt : Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getDeliveryRequestId() { return deliveryRequestId; }
    public UUID getRunnerUserId() { return runnerUserId; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public Instant getRecordedAt() { return recordedAt; }
}
