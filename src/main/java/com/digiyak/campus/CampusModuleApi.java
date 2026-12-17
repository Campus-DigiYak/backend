package com.digiyak.campus;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public campus contract used by Delivery to validate service-area locations and server-priced quotes.
 */
public interface CampusModuleApi {

    DeliveryQuote quote(UUID campusId, UUID pickupLandmarkId, UUID dropoffLandmarkId);

    void validateDeliveryLocations(
            UUID campusId,
            UUID pickupLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            UUID pickupZoneId,
            UUID dropoffLandmarkId,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            UUID dropoffZoneId
    );

    record DeliveryQuote(long deliveryFeePesewas, long runnerPayoutPesewas, long platformCutPesewas,
                         int platformCutBps, int estimatedWalkMinutes, long distanceMeters) {
    }
}
