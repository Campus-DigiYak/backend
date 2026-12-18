package com.digiyak.campus;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public service-area contract used by Delivery to validate locations and calculate server-priced quotes.
 */
public interface CampusModuleApi {

    DeliveryQuote quote(UUID campusId, UUID pickupLandmarkId, UUID dropoffLandmarkId);

    DeliveryQuote quote(
            UUID campusId,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    );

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
