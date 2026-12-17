package com.digiyak.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ledger_accounts", schema = "finance")
public class LedgerAccount {

    @Id
    private UUID id;

    @Column(name = "owner_user_id")
    private UUID ownerUserId;

    @Column(name = "campus_id")
    private UUID campusId;

    @Column(name = "account_type", nullable = false, length = 40)
    private String accountType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerAccount() {
    }

    public LedgerAccount(UUID ownerUserId, UUID campusId, String accountType) {
        this.id = UUID.randomUUID();
        this.ownerUserId = ownerUserId;
        this.campusId = campusId;
        this.accountType = accountType;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOwnerUserId() { return ownerUserId; }
    public UUID getCampusId() { return campusId; }
    public String getAccountType() { return accountType; }
    public Instant getCreatedAt() { return createdAt; }
}
