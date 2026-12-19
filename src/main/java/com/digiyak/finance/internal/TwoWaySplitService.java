package com.digiyak.finance.internal;

import com.digiyak.delivery.domain.DeliveryEvents.DeliveryCompletedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Settles every completed delivery into the double-entry ledger (85%/15% split or physical-cash commission debt).
 */
@Component
public class TwoWaySplitService {

    private final DoubleEntryLedgerService ledgerService;

    public TwoWaySplitService(DoubleEntryLedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @ApplicationModuleListener
    public void settleCompletedDelivery(DeliveryCompletedEvent event) {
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
