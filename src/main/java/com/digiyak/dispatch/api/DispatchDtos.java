package com.digiyak.dispatch.api;

import com.digiyak.delivery.DeliveryModuleApi.OpenDelivery;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Container for Dispatch request/response DTO records (merged into {@code dispatch.api}).
 */
public final class DispatchDtos {

    private DispatchDtos() {
    }

    public record RunnerAssignmentResponse(
            UUID id,
            UUID deliveryRequestId,
            String trackingCode,
            UUID campusId,
            String source,
            String packageCategory,
            String packageDescription,
            String paymentMethod,
            String status,
            long deliveryFeePesewas,
            long runnerPayoutPesewas,
            long platformCutPesewas,
            int estimatedWalkMinutes,
            int distanceMeters,
            String pickupLabel,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            String dropoffLabel,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            String recipientName,
            String recipientPhone,
            Instant createdAt
    ) {
        public static RunnerAssignmentResponse from(OpenDelivery delivery) {
            double pLat = delivery.pickupLat() != null ? delivery.pickupLat().doubleValue() : 0.0;
            double pLng = delivery.pickupLng() != null ? delivery.pickupLng().doubleValue() : 0.0;
            double dLat = delivery.dropoffLat() != null ? delivery.dropoffLat().doubleValue() : 0.0;
            double dLng = delivery.dropoffLng() != null ? delivery.dropoffLng().doubleValue() : 0.0;
            double distance = distanceMeters(pLat, pLng, dLat, dLng);
            return new RunnerAssignmentResponse(
                    delivery.id(),
                    delivery.id(),
                    delivery.trackingCode(),
                    delivery.campusId(),
                    delivery.source(),
                    delivery.packageCategory(),
                    delivery.packageDescription(),
                    delivery.paymentMethod(),
                    delivery.status(),
                    delivery.deliveryFeePesewas(),
                    delivery.runnerPayoutPesewas(),
                    delivery.platformCutPesewas(),
                    Math.max(5, (int) Math.ceil(distance / 400.0)),
                    (int) Math.ceil(distance),
                    delivery.pickupLabel(),
                    delivery.pickupLat(),
                    delivery.pickupLng(),
                    delivery.dropoffLabel(),
                    delivery.dropoffLat(),
                    delivery.dropoffLng(),
                    delivery.recipientName(),
                    delivery.recipientPhone(),
                    delivery.createdAt()
            );
        }

        private static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
            double earthRadiusMeters = 6_371_000;
            double latDistance = Math.toRadians(lat2 - lat1);
            double lngDistance = Math.toRadians(lng2 - lng1);
            double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                    + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                    * Math.sin(lngDistance / 2) * Math.sin(lngDistance / 2);
            return earthRadiusMeters * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        }
    }
}
