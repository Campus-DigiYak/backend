package com.digiyak.dispatch.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Runner availability, multi-vehicle setup, and most recently accepted GPS fix. */
@Entity
@Table(name = "runner_profiles", schema = "dispatch")
public class RunnerProfile {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "campus_id", nullable = false)
    private UUID campusId;

    @Column(name = "is_online", nullable = false)
    private boolean online;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "runner_profile_transport_modes",
            schema = "dispatch",
            joinColumns = @JoinColumn(name = "runner_user_id")
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "transport_mode", nullable = false, length = 20)
    private Set<TransportMode> supportedTransportModes = EnumSet.noneOf(TransportMode.class);

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "location_updated_at")
    private Instant locationUpdatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RunnerProfile() {
    }

    public RunnerProfile(UUID userId, UUID campusId) {
        this.userId = userId;
        this.campusId = campusId;
        this.online = false;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public void replaceSupportedTransportModes(Set<TransportMode> modes) {
        this.supportedTransportModes = modes == null || modes.isEmpty()
                ? EnumSet.noneOf(TransportMode.class)
                : EnumSet.copyOf(modes);
    }

    public void updateLocation(BigDecimal latitude, BigDecimal longitude, Instant recordedAt) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.locationUpdatedAt = recordedAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public boolean isEligibleForAssignments() {
        return online && !supportedTransportModes.isEmpty();
    }

    public UUID getUserId() { return userId; }
    public UUID getCampusId() { return campusId; }
    public boolean isOnline() { return online; }
    public Set<TransportMode> getSupportedTransportModes() {
        return Collections.unmodifiableSet(supportedTransportModes);
    }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public Instant getLocationUpdatedAt() { return locationUpdatedAt; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
