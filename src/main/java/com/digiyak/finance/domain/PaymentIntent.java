package com.digiyak.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_intents", schema = "finance")
public class PaymentIntent {

    public enum Status { PENDING, SUCCEEDED, FAILED, CANCELLED }

    @Id
    private UUID id;

    @Column(name = "delivery_request_id", nullable = false)
    private UUID deliveryRequestId;

    @Column(name = "customer_user_id", nullable = false)
    private UUID customerUserId;

    @Column(nullable = false, unique = true, length = 128)
    private String reference;

    @Column(name = "amount_pesewas", nullable = false)
    private long amountPesewas;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 24)
    private String provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Status status;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "gateway_reference", length = 128)
    private String gatewayReference;

    @Column(name = "checkout_url", length = 1000)
    private String checkoutUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected PaymentIntent() {
    }

    public PaymentIntent(
            UUID deliveryRequestId,
            UUID customerUserId,
            String reference,
            long amountPesewas,
            String provider,
            String idempotencyKey
    ) {
        this.id = UUID.randomUUID();
        this.deliveryRequestId = deliveryRequestId;
        this.customerUserId = customerUserId;
        this.reference = reference;
        this.amountPesewas = amountPesewas;
        this.currency = "GHS";
        this.provider = provider;
        this.status = Status.PENDING;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void attachGateway(String gatewayReference, String checkoutUrl) {
        this.gatewayReference = gatewayReference;
        this.checkoutUrl = checkoutUrl;
        this.updatedAt = Instant.now();
    }

    public boolean markSucceeded() {
        if (status == Status.SUCCEEDED) {
            return false;
        }
        this.status = Status.SUCCEEDED;
        this.paidAt = Instant.now();
        this.updatedAt = this.paidAt;
        return true;
    }

    public UUID getId() { return id; }
    public UUID getDeliveryRequestId() { return deliveryRequestId; }
    public UUID getCustomerUserId() { return customerUserId; }
    public String getReference() { return reference; }
    public long getAmountPesewas() { return amountPesewas; }
    public String getCurrency() { return currency; }
    public String getProvider() { return provider; }
    public Status getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getGatewayReference() { return gatewayReference; }
    public String getCheckoutUrl() { return checkoutUrl; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getPaidAt() { return paidAt; }
    public long getVersion() { return version; }
}
