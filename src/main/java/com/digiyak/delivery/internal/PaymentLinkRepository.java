package com.digiyak.delivery.internal;

import com.digiyak.delivery.domain.PaymentLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Spring Data JPA repository for {@link PaymentLink} inside {@code delivery.internal}. */
public interface PaymentLinkRepository extends JpaRepository<PaymentLink, UUID> {

    Optional<PaymentLink> findByShortCode(String shortCode);

    Optional<PaymentLink> findByDeliveryRequestId(UUID deliveryRequestId);

    List<PaymentLink> findByDeliveryRequestIdIn(Collection<UUID> deliveryRequestIds);
}
