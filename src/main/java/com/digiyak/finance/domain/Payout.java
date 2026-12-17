package com.digiyak.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payouts", schema = "finance")
public class Payout {

    public enum Status { REQUESTED, PAID, FAILED }

    @Id
    private UUID id;

    @Column(name = "runner_user_id", nullable = false)
    private UUID runnerUserId;

    @Column(name = "amount_pesewas", nullable = false)
    private long amountPesewas;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(nullable = false, unique = true, length = 128)
    private String reference;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    protected Payout() {
    }

    public Payout(UUID runnerUserId, long amountPesewas, String reference, String idempotencyKey, boolean paid) {
        this.id = UUID.randomUUID();
        this.runnerUserId = runnerUserId;
        this.amountPesewas = amountPesewas;
        this.reference = reference;
        this.idempotencyKey = idempotencyKey;
        this.status = paid ? Status.PAID : Status.REQUESTED;
        this.createdAt = Instant.now();
        this.paidAt = paid ? this.createdAt : null;
    }

    public UUID getId() { return id; }
    public UUID getRunnerUserId() { return runnerUserId; }
    public long getAmountPesewas() { return amountPesewas; }
    public Status getStatus() { return status; }
    public String getReference() { return reference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPaidAt() { return paidAt; }
}
