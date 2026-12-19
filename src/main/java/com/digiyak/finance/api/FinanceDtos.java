package com.digiyak.finance.api;

import com.digiyak.finance.domain.LedgerEntry;
import com.digiyak.finance.domain.PaymentIntent;
import com.digiyak.finance.domain.Payout;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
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
            UUID id,
            UUID transactionId,
            String direction,
            String entryType,
            String accountCode,
            String description,
            long amountPesewas,
            String reference,
            Instant createdAt
    ) {
        public static LedgerEntryResponse from(
                LedgerEntry entry,
                String accountCode,
                String description,
                String reference
        ) {
            String type = entry.getEntryType().name();
            return new LedgerEntryResponse(
                    entry.getId(),
                    entry.getTransactionId(),
                    type,
                    type,
                    accountCode,
                    description,
                    entry.getAmountPesewas(),
                    reference != null ? reference : entry.getTransactionId().toString().substring(0, 8),
                    entry.getCreatedAt()
            );
        }
    }

    public record PayoutRequestResponse(
            UUID id,
            String reference,
            long amountPesewas,
            String momoProvider,
            String momoNumber,
            Payout.Status status,
            Instant createdAt,
            Instant paidAt
    ) {
        public static PayoutRequestResponse from(Payout payout, String momoProvider, String momoNumber) {
            return new PayoutRequestResponse(
                    payout.getId(),
                    payout.getReference(),
                    payout.getAmountPesewas(),
                    momoProvider,
                    momoNumber,
                    payout.getStatus(),
                    payout.getCreatedAt(),
                    payout.getPaidAt()
            );
        }
    }

    public record LedgerAuditSummaryResponse(
            long totalDebitsPesewas,
            long totalCreditsPesewas,
            boolean balanced,
            List<LedgerEntryResponse> entries
    ) {
    }
}
