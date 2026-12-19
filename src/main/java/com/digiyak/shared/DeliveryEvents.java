package com.digiyak.shared;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Cross-module domain events published via the Transactional Outbox and consumed by
 * Dispatch, Finance, and Delivery without creating disallowed named-interface dependencies.
 */
public final class DeliveryEvents {

    private DeliveryEvents() {
    }

    /** Consumed by Dispatch to create an open gig and push it over SSE to online runners. */
    public record DeliveryReadyForDispatchEvent(
            UUID deliveryRequestId,
            String trackingCode,
            UUID campusId,
            String paymentMethod,
            String pickupLabel,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            String dropoffLabel,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            long runnerPayoutPesewas,
            Instant occurredAt
    ) {
    }

    /** Consumed by Finance/Gateway to trigger a MoMo prompt when runner arrives for Pay-After-Delivery. */
    public record DeliveryHandoffPaymentRequestedEvent(
            UUID deliveryRequestId,
            String trackingCode,
            String shortPayLinkCode,
            long amountPesewas,
            String recipientPhone,
            Instant occurredAt
    ) {
    }

    /** Consumed by Finance Ledger to execute the 85%/15% two-way split or debit cash commission. */
    public record DeliveryCompletedEvent(
            UUID deliveryRequestId,
            String trackingCode,
            UUID campusId,
            UUID runnerUserId,
            String paymentMethod,
            long deliveryFeePesewas,
            long runnerPayoutPesewas,
            long platformCutPesewas,
            boolean cashCollected,
            Instant occurredAt
    ) {
    }

    /** Consumed by Dispatch (cancel assignment) and Finance (issue refund if already prepaid). */
    public record DeliveryCancelledEvent(
            UUID deliveryRequestId,
            String trackingCode,
            UUID campusId,
            UUID requesterUserId,
            String paymentMethod,
            boolean requiresRefund,
            String reason,
            Instant occurredAt
    ) {
    }
}
