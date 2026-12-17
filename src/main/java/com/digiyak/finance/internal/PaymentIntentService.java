package com.digiyak.finance.internal;

import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.finance.domain.PaymentIntent;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class PaymentIntentService {

    private final PaymentIntentRepository paymentIntentRepository;
    private final PaymentGatewayRouter gatewayRouter;
    private final DeliveryModuleApi deliveryModuleApi;
    private final DoubleEntryLedgerService ledgerService;

    public PaymentIntentService(
            PaymentIntentRepository paymentIntentRepository,
            PaymentGatewayRouter gatewayRouter,
            DeliveryModuleApi deliveryModuleApi,
            DoubleEntryLedgerService ledgerService
    ) {
        this.paymentIntentRepository = paymentIntentRepository;
        this.gatewayRouter = gatewayRouter;
        this.deliveryModuleApi = deliveryModuleApi;
        this.ledgerService = ledgerService;
    }

    public PaymentIntent initialize(
            AuthenticatedUser actor,
            UUID deliveryRequestId,
            String idempotencyKey
    ) {
        requireIdempotencyKey(idempotencyKey);
        if (deliveryRequestId == null) {
            throw ApiException.badRequest("DELIVERY_ID_REQUIRED", "deliveryRequestId is required");
        }

        var existing = paymentIntentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            PaymentIntent intent = existing.get();
            requireOwner(actor, intent);
            if (!intent.getDeliveryRequestId().equals(deliveryRequestId)) {
                throw ApiException.conflict("IDEMPOTENCY_KEY_CONFLICT",
                        "Idempotency-Key was already used for a different delivery");
            }
            return intent;
        }

        DeliveryModuleApi.DeliverySummary delivery = deliveryModuleApi.getSummary(deliveryRequestId);
        requireDeliveryOwner(actor, delivery.requesterUserId());
        requirePayableDelivery(String.valueOf(delivery.paymentMethod()), String.valueOf(delivery.status()));

        PaymentIntent intent = paymentIntentRepository.save(new PaymentIntent(
                delivery.id(),
                actor.userId(),
                "DYK-" + UUID.randomUUID().toString().replace("-", ""),
                delivery.deliveryFeePesewas(),
                gatewayRouter.providerName(),
                idempotencyKey
        ));
        PaymentGateway.Initialization initialized = gatewayRouter.initialize(
                intent.getReference(),
                intent.getAmountPesewas(),
                actor.email(),
                delivery.id()
        );
        intent.attachGateway(initialized.gatewayReference(), initialized.checkoutUrl());
        return intent;
    }

    public PaymentIntent verify(AuthenticatedUser actor, String reference) {
        PaymentIntent intent = findIntent(reference);
        requireOwner(actor, intent);
        if (intent.getStatus() == PaymentIntent.Status.SUCCEEDED) {
            return intent;
        }
        if (gatewayRouter.isMockMode()) {
            return intent;
        }
        PaymentGateway.Verification verification = gatewayRouter.verify(reference);
        if (verification.successful()) {
            return confirm(intent, verification.amountPesewas(), verification.currency(),
                    verification.gatewayReference());
        }
        return intent;
    }

    public PaymentIntent approveMock(AuthenticatedUser actor, String reference) {
        if (!gatewayRouter.isMockMode()) {
            throw ApiException.notFound("MOCK_PAYMENT_DISABLED", "Mock payment approval is disabled");
        }
        PaymentIntent intent = findIntent(reference);
        requireOwner(actor, intent);
        if (intent.getStatus() == PaymentIntent.Status.SUCCEEDED) {
            return intent;
        }
        return confirm(intent, intent.getAmountPesewas(), intent.getCurrency(), intent.getReference());
    }

    public void confirmWebhook(String reference, long amountPesewas, String currency, String gatewayReference) {
        PaymentIntent intent = findIntent(reference);
        if (!"paystack".equals(intent.getProvider())) {
            throw ApiException.unprocessable("PAYMENT_PROVIDER_MISMATCH", "Webhook provider does not match intent");
        }
        confirm(intent, amountPesewas, currency, gatewayReference);
    }

    @Transactional(readOnly = true)
    public PaymentIntent getOwnedIntent(AuthenticatedUser actor, String reference) {
        PaymentIntent intent = findIntent(reference);
        requireOwner(actor, intent);
        return intent;
    }

    private PaymentIntent confirm(
            PaymentIntent intent,
            long amountPesewas,
            String currency,
            String gatewayReference
    ) {
        if (amountPesewas != intent.getAmountPesewas() || !"GHS".equalsIgnoreCase(currency)
                || !intent.getReference().equals(gatewayReference)) {
            throw ApiException.unprocessable("PAYMENT_AMOUNT_MISMATCH",
                    "Verified provider payment does not match the persisted payment intent");
        }
        if (intent.getStatus() == PaymentIntent.Status.SUCCEEDED) {
            return intent;
        }

        DeliveryModuleApi.DeliverySummary delivery = deliveryModuleApi.getSummary(intent.getDeliveryRequestId());
        if (!intent.getCustomerUserId().equals(delivery.requesterUserId())
                || delivery.deliveryFeePesewas() != intent.getAmountPesewas()) {
            throw ApiException.conflict("PAYMENT_DELIVERY_MISMATCH",
                    "Payment intent no longer matches the delivery");
        }
        requirePayableDelivery(String.valueOf(delivery.paymentMethod()), String.valueOf(delivery.status()));

        intent.markSucceeded();
        ledgerService.recordCollection(
                intent.getReference(),
                intent.getDeliveryRequestId(),
                delivery.campusId(),
                intent.getAmountPesewas()
        );
        deliveryModuleApi.markPaymentConfirmed(
                intent.getDeliveryRequestId(),
                intent.getCustomerUserId(),
                intent.getReference()
        );
        return intent;
    }

    private PaymentIntent findIntent(String reference) {
        if (reference == null || reference.isBlank()) {
            throw ApiException.badRequest("PAYMENT_REFERENCE_REQUIRED", "Payment reference is required");
        }
        return paymentIntentRepository.findByReference(reference.trim())
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Payment reference not found"));
    }

    private void requireOwner(AuthenticatedUser actor, PaymentIntent intent) {
        if (actor == null || !intent.getCustomerUserId().equals(actor.userId())) {
            throw ApiException.forbidden("PAYMENT_ACCESS_DENIED", "Payment intent belongs to another customer");
        }
    }

    private void requireDeliveryOwner(AuthenticatedUser actor, UUID ownerUserId) {
        if (actor == null || !actor.userId().equals(ownerUserId)) {
            throw ApiException.forbidden("PAYMENT_ACCESS_DENIED", "Only the delivery customer can initiate payment");
        }
    }

    private void requirePayableDelivery(String method, String status) {
        boolean prepaid = "MOMO_PREPAID".equals(method) && "AWAITING_PAYMENT".equals(status);
        boolean handoff = "MOMO_PAY_AFTER_DELIVERY".equals(method)
                && "AWAITING_HANDOFF_PAYMENT".equals(status);
        if (!prepaid && !handoff) {
            throw ApiException.conflict("DELIVERY_NOT_PAYABLE",
                    "Delivery is not waiting for a supported MoMo payment");
        }
    }

    private void requireIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required");
        }
        if (key.length() > 128) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_TOO_LONG", "Idempotency-Key must be 128 characters or fewer");
        }
    }
}
