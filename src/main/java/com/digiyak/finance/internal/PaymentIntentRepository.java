package com.digiyak.finance.internal;

import com.digiyak.finance.domain.PaymentIntent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentIntentRepository extends JpaRepository<PaymentIntent, UUID> {

    Optional<PaymentIntent> findByReference(String reference);

    Optional<PaymentIntent> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentIntent> findFirstByDeliveryRequestIdAndCustomerUserIdOrderByCreatedAtDesc(
            UUID deliveryRequestId,
            UUID customerUserId
    );
}
