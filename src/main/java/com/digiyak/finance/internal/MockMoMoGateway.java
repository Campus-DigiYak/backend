package com.digiyak.finance.internal;

import org.springframework.stereotype.Component;

import java.util.UUID;

/** Offline provider. A pending intent can be completed only through the explicit mock approval endpoint. */
@Component("mockMoMoGateway")
public class MockMoMoGateway implements PaymentGateway {

    @Override
    public Initialization initialize(String reference, long amountPesewas, String customerEmail, UUID deliveryRequestId) {
        return new Initialization(reference, null);
    }

    @Override
    public Verification verify(String reference) {
        return new Verification(false, 0, "GHS", reference);
    }

    @Override
    public boolean verifyWebhookSignature(String signature, String payload) {
        return false;
    }
}
