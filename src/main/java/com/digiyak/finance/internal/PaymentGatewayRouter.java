package com.digiyak.finance.internal;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PaymentGatewayRouter {

    private final PaymentGateway mockGateway;
    private final PaymentGateway paystackGateway;
    private final boolean mockMode;

    public PaymentGatewayRouter(
            @Qualifier("mockMoMoGateway") PaymentGateway mockGateway,
            @Qualifier("paystackMoMoGateway") PaymentGateway paystackGateway,
            @Value("${digiyak.payment.provider:mock}") String provider
    ) {
        this.mockGateway = mockGateway;
        this.paystackGateway = paystackGateway;
        if (!"mock".equalsIgnoreCase(provider) && !"paystack".equalsIgnoreCase(provider)) {
            throw new IllegalArgumentException("Unsupported payment provider: " + provider);
        }
        this.mockMode = "mock".equalsIgnoreCase(provider);
    }

    public boolean isMockMode() {
        return mockMode;
    }

    public String providerName() {
        return mockMode ? "mock" : "paystack";
    }

    public PaymentGateway.Initialization initialize(
            String reference,
            long amountPesewas,
            String customerEmail,
            UUID deliveryRequestId
    ) {
        return gateway().initialize(reference, amountPesewas, customerEmail, deliveryRequestId);
    }

    public PaymentGateway.Verification verify(String reference) {
        return gateway().verify(reference);
    }

    public boolean verifyWebhookSignature(String signature, String payload) {
        return !mockMode && paystackGateway.verifyWebhookSignature(signature, payload);
    }

    private PaymentGateway gateway() {
        return mockMode ? mockGateway : paystackGateway;
    }
}
