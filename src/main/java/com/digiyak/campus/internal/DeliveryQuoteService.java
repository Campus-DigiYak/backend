package com.digiyak.campus.internal;

import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.domain.Campus;
import com.digiyak.campus.internal.GeofenceService.LandmarkPoint;
import com.digiyak.shared.ApiException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Deterministic delivery quote calculator using distance (GHS 8.00 base + GHS 2.50/km)
 * and package weight (GHS 2.00/kg above 1 kg), split into runner share and platform cut.
 */
@Service
public class DeliveryQuoteService {

    private static final long BASE_FEE_PESEWAS = 800L;
    private static final double PER_KM_PESEWAS = 250.0;
    private static final double PER_EXTRA_KG_PESEWAS = 200.0;
    private static final long MIN_DISTANCE_METERS = 10L;

    private final GeofenceService geofenceService;

    public DeliveryQuoteService(GeofenceService geofenceService) {
        this.geofenceService = geofenceService;
    }

    public QuoteResponse calculateQuote(
            Campus campus,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    ) {
        UUID campusId = campus.getId();
        if (pickupLandmarkId != null && pickupLandmarkId.equals(dropoffLandmarkId)) {
            throw ApiException.badRequest("SAME_DELIVERY_LOCATION", "Pickup and drop-off locations must be different");
        }
        LandmarkPoint pickup = geofenceService.requirePoint(campusId, pickupLandmarkId, pickupLat, pickupLng, "pickup");
        LandmarkPoint dropoff = geofenceService.requirePoint(campusId, dropoffLandmarkId, dropoffLat, dropoffLng, "drop-off");
        long distanceMeters = Math.round(haversineMeters(
                pickup.latitude().doubleValue(),
                pickup.longitude().doubleValue(),
                dropoff.latitude().doubleValue(),
                dropoff.longitude().doubleValue()
        ));

        if (distanceMeters < MIN_DISTANCE_METERS) {
            throw ApiException.badRequest("SAME_DELIVERY_LOCATION", "Pickup and drop-off locations must be different");
        }

        double distanceKm = distanceMeters / 1000.0;
        double effectiveWeightKg = (weightKg != null && weightKg > 0 && Double.isFinite(weightKg)) ? weightKg : 1.0;

        long distanceFeePesewas = Math.round(distanceKm * PER_KM_PESEWAS);
        long weightFeePesewas = Math.round(Math.max(0.0, effectiveWeightKg - 1.0) * PER_EXTRA_KG_PESEWAS);
        long fee = Math.max(BASE_FEE_PESEWAS, BASE_FEE_PESEWAS + distanceFeePesewas + weightFeePesewas);

        int estimatedMinutes = Math.max(5, (int) Math.ceil(distanceKm / 0.4));
        long platformCut = Math.round(fee * campus.getPlatformCutBps() / 10000.0);
        return new QuoteResponse(
                fee,
                fee - platformCut,
                platformCut,
                estimatedMinutes,
                distanceMeters
        );
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusMeters = 6_371_000.0;
        double latDelta = Math.toRadians(lat2 - lat1);
        double lonDelta = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDelta / 2) * Math.sin(latDelta / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDelta / 2) * Math.sin(lonDelta / 2);
        return earthRadiusMeters * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
