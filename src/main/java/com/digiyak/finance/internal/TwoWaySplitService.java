package com.digiyak.finance.internal;

import com.digiyak.delivery.domain.DeliveryEvents.DeliveryCompletedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class TwoWaySplitService {

    private final DoubleEntryLedgerService ledgerService;

    public TwoWaySplitService(DoubleEntryLedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @ApplicationModuleListener
    public void settleCompletedDelivery(DeliveryCompletedEvent event) {
        if ("MOMO_PAY_AFTER_DELIVERY".equals(String.valueOf(event.paymentMethod()))) {
            // Delivery's current completion notification does not expose the assigned runner on handoff payment.
            return;
        }
        ledgerService.settleCompletedDelivery(
                "delivery-settlement:" + event.deliveryRequestId(),
                event.deliveryRequestId(),
                event.campusId(),
                event.runnerUserId(),
                event.deliveryFeePesewas(),
                event.runnerPayoutPesewas(),
                event.platformCutPesewas(),
                "PHYSICAL_CASH".equals(String.valueOf(event.paymentMethod())) && event.cashCollected()
        );
    }
}
