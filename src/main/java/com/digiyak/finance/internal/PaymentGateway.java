package com.digiyak.finance.internal;

import java.util.UUID;

/** Server-side contract for collection providers. */
public interface PaymentGateway {

    Initialization initialize(String reference, long amountPesewas, String customerEmail, UUID deliveryRequestId);

    Verification verify(String reference);

    boolean verifyWebhookSignature(String signature, String payload);

    record Initialization(String gatewayReference, String checkoutUrl) {
    }

    record Verification(boolean successful, long amountPesewas, String currency, String gatewayReference) {
    }
}
