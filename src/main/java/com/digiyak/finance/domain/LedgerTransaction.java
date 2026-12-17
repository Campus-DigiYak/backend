package com.digiyak.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ledger_transactions", schema = "finance")
public class LedgerTransaction {

    @Id
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 160)
    private String idempotencyKey;

    @Column(name = "external_reference", length = 128)
    private String externalReference;

    @Column(name = "campus_id")
    private UUID campusId;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerTransaction() {
    }

    public LedgerTransaction(String idempotencyKey, String externalReference, UUID campusId, String description) {
        this.id = UUID.randomUUID();
        this.idempotencyKey = idempotencyKey;
        this.externalReference = externalReference;
        this.campusId = campusId;
        this.description = description;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getExternalReference() { return externalReference; }
    public UUID getCampusId() { return campusId; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
