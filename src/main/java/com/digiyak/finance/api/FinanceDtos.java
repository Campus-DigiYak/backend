package com.digiyak.finance.api;

import com.digiyak.finance.domain.LedgerEntry;
import com.digiyak.finance.domain.PaymentIntent;
import com.digiyak.finance.domain.Payout;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public final class FinanceDtos {

    private FinanceDtos() {
    }

    public record InitializePaymentRequest(@NotNull UUID deliveryRequestId) {
    }

    public record VerifyPaymentRequest(@NotBlank String reference) {
    }

    public record PaymentResponse(
            String reference,
            UUID deliveryRequestId,
            long amountPesewas,
            String currency,
            String provider,
            PaymentIntent.Status status,
            String checkoutUrl,
            boolean mockApprovalRequired
    ) {
        public static PaymentResponse from(PaymentIntent intent, boolean mockMode) {
            return new PaymentResponse(
                    intent.getReference(),
                    intent.getDeliveryRequestId(),
                    intent.getAmountPesewas(),
                    intent.getCurrency(),
                    intent.getProvider(),
                    intent.getStatus(),
                    intent.getCheckoutUrl(),
                    mockMode && intent.getStatus() == PaymentIntent.Status.PENDING
            );
        }
    }

    public record WalletResponse(UUID userId, String currency, long balancePesewas, long cashFloatPesewas) {
    }

    public record LedgerEntryResponse(
            UUID transactionId,
            String entryType,
            long amountPesewas,
            Instant createdAt
    ) {
        public static LedgerEntryResponse from(LedgerEntry entry) {
            return new LedgerEntryResponse(
                    entry.getTransactionId(),
                    entry.getEntryType().name(),
                    entry.getAmountPesewas(),
                    entry.getCreatedAt()
            );
        }
    }

    public record PayoutRequestResponse(
            UUID id,
            String reference,
            long amountPesewas,
            Payout.Status status,
            Instant createdAt,
            Instant paidAt
    ) {
        public static PayoutRequestResponse from(Payout payout) {
            return new PayoutRequestResponse(
                    payout.getId(),
                    payout.getReference(),
                    payout.getAmountPesewas(),
                    payout.getStatus(),
                    payout.getCreatedAt(),
                    payout.getPaidAt()
            );
        }
    }

    public record LedgerAuditResponse(
            long transactionsChecked,
            long entriesChecked,
            long unbalancedTransactions,
            long debitsPesewas,
            long creditsPesewas
    ) {
    }

    public record LedgerTransactionAuditResponse(
            UUID id,
            String externalReference,
            String description,
            UUID campusId,
            Instant createdAt,
            long debitPesewas,
            long creditPesewas,
            boolean balanced
    ) {
    }
}
