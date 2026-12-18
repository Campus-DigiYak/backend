package com.digiyak.campus.internal;

import com.digiyak.campus.CampusModuleApi;
import com.digiyak.campus.CampusModuleApi.DeliveryQuote;
import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.CampusZoneResponse;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.domain.Campus;
import com.digiyak.shared.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CampusService implements CampusModuleApi {

    private static final String LANDMARK_SELECT = """
            SELECT l.id, l.campus_id, l.zone_id, z.name AS zone_name, l.name, l.category,
                   l.latitude, l.longitude, l.instructions_hint
            FROM campus.campus_landmarks l
            JOIN campus.campus_zones z ON z.id = l.zone_id
            WHERE l.campus_id = ? AND l.active = TRUE
            """;

    private final CampusRepository campusRepository;
    private final JdbcTemplate jdbcTemplate;

    public CampusService(CampusRepository campusRepository, JdbcTemplate jdbcTemplate) {
        this.campusRepository = campusRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<CampusResponse> listActiveCampuses() {
        return campusRepository.findAllByActiveTrueOrderByNameAsc().stream()
                .map(CampusResponse::from)
                .toList();
    }

    public CampusMapDataResponse getMapData(UUID campusId) {
        Campus campus = requireActiveCampus(campusId);
        List<CampusZoneResponse> zones = jdbcTemplate.query(
                """
                SELECT id, campus_id, code, name, base_fee_pesewas
                FROM campus.campus_zones
                WHERE campus_id = ? AND active = TRUE
                ORDER BY name
                """,
                (rs, rowNum) -> new CampusZoneResponse(
                        rs.getObject("id", UUID.class),
                        rs.getObject("campus_id", UUID.class),
                        rs.getString("name"),
                        rs.getString("code"),
                        rs.getLong("base_fee_pesewas")
                ),
                campusId
        );
        List<LandmarkResponse> landmarks = getLandmarks(campusId, null);
        return new CampusMapDataResponse(CampusResponse.from(campus), null, zones, landmarks);
    }

    public List<LandmarkResponse> getLandmarks(UUID campusId, String category) {
        requireActiveCampus(campusId);
        String sql = LANDMARK_SELECT + (category == null ? "" : " AND l.category = ?") + " ORDER BY l.name";
        if (category == null) {
            return jdbcTemplate.query(sql, CampusService::mapLandmark, campusId);
        }
        return jdbcTemplate.query(sql, CampusService::mapLandmark, campusId, category);
    }

    public QuoteResponse quoteResponse(
            UUID campusId,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    ) {
        Campus campus = requireActiveCampus(campusId);
        if (pickupLandmarkId != null && pickupLandmarkId.equals(dropoffLandmarkId)) {
            throw ApiException.badRequest("SAME_DELIVERY_LOCATION", "Pickup and drop-off locations must be different");
        }
        LandmarkPoint pickup = requirePoint(campusId, pickupLandmarkId, pickupLat, pickupLng, "pickup");
        LandmarkPoint dropoff = requirePoint(campusId, dropoffLandmarkId, dropoffLat, dropoffLng, "drop-off");
        long distanceMeters = Math.round(distanceMeters(
                pickup.latitude().doubleValue(), pickup.longitude().doubleValue(),
                dropoff.latitude().doubleValue(), dropoff.longitude().doubleValue()
        ));

        if (distanceMeters < 10) {
            throw ApiException.badRequest("SAME_DELIVERY_LOCATION", "Pickup and drop-off locations must be different");
        }

        double distanceKm = distanceMeters / 1000.0;
        double effectiveWeightKg = (weightKg != null && weightKg > 0) ? weightKg : 1.0;

        long baseFeePesewas = 800L; // GHS 8.00 base fare
        long distanceFeePesewas = Math.round(distanceKm * 250.0); // GHS 2.50 per km
        long weightFeePesewas = Math.round(Math.max(0.0, effectiveWeightKg - 1.0) * 200.0); // GHS 2.00 per kg above 1kg
        long fee = Math.max(800L, baseFeePesewas + distanceFeePesewas + weightFeePesewas);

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

    @Override
    public DeliveryQuote quote(UUID campusId, UUID pickupLandmarkId, UUID dropoffLandmarkId) {
        return quote(campusId, pickupLandmarkId, dropoffLandmarkId, null, null, null, null, 1.0);
    }

    @Override
    public DeliveryQuote quote(
            UUID campusId,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    ) {
        QuoteResponse quote = quoteResponse(
                campusId, pickupLandmarkId, dropoffLandmarkId,
                pickupLat, pickupLng, dropoffLat, dropoffLng, weightKg
        );
        return new DeliveryQuote(
                quote.deliveryFeePesewas(),
                quote.runnerPayoutPesewas(),
                quote.platformCutPesewas(),
                requireActiveCampus(campusId).getPlatformCutBps(),
                quote.estimatedWalkMinutes(),
                quote.distanceMeters()
        );
    }

    @Override
    public void validateDeliveryLocations(
            UUID campusId,
            UUID pickupLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            UUID pickupZoneId,
            UUID dropoffLandmarkId,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            UUID dropoffZoneId
    ) {
        requireActiveCampus(campusId);
        validateLandmarkZone(campusId, pickupLandmarkId, pickupLat, pickupLng, pickupZoneId, "pickup");
        validateLandmarkZone(campusId, dropoffLandmarkId, dropoffLat, dropoffLng, dropoffZoneId, "drop-off");
    }

    private Campus requireActiveCampus(UUID campusId) {
        return campusRepository.findByIdAndActiveTrue(campusId)
                .orElseThrow(() -> ApiException.notFound("CAMPUS_NOT_FOUND", "Active campus not found"));
    }

    private LandmarkPoint requirePoint(
            UUID campusId, UUID landmarkId, BigDecimal latitude, BigDecimal longitude, String label
    ) {
        if (landmarkId != null) {
            List<LandmarkPoint> points = jdbcTemplate.query(
                    """
                    SELECT id, zone_id, latitude, longitude
                    FROM campus.campus_landmarks
                    WHERE id = ? AND campus_id = ? AND active = TRUE
                    """,
                    (rs, rowNum) -> new LandmarkPoint(
                            rs.getObject("zone_id", UUID.class),
                            rs.getBigDecimal("latitude"),
                            rs.getBigDecimal("longitude")
                    ),
                    landmarkId, campusId
            );
            if (points.isEmpty()) {
                throw ApiException.badRequest("LANDMARK_OUTSIDE_CAMPUS", "The selected " + label + " landmark is not in this campus");
            }
            return points.get(0);
        }
        if (latitude == null || longitude == null) {
            throw ApiException.badRequest("LOCATION_REQUIRED", "Provide a campus landmark or coordinates for " + label);
        }
        return new LandmarkPoint(null, latitude, longitude);
    }

    private void validateLandmarkZone(
            UUID campusId,
            UUID landmarkId,
            BigDecimal latitude,
            BigDecimal longitude,
            UUID zoneId,
            String label
    ) {
        if (landmarkId == null) {
            if (latitude == null || longitude == null) {
                throw ApiException.badRequest("LOCATION_REQUIRED", "Provide coordinates for " + label);
            }
            return;
        }
        Integer matches = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM campus.campus_landmarks
                WHERE id = ? AND campus_id = ? AND zone_id = ? AND active = TRUE
                  AND latitude BETWEEN ? - 0.000050 AND ? + 0.000050
                  AND longitude BETWEEN ? - 0.000050 AND ? + 0.000050
                """,
                Integer.class,
                landmarkId, campusId, zoneId, latitude, latitude, longitude, longitude
        );
        if (matches == null || matches != 1) {
            throw ApiException.badRequest(
                    "LANDMARK_ZONE_MISMATCH",
                    "The selected " + label + " landmark does not belong to the supplied service zone"
            );
        }
    }

    private static LandmarkResponse mapLandmark(ResultSet rs, int rowNum) throws SQLException {
        return new LandmarkResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("campus_id", UUID.class),
                rs.getObject("zone_id", UUID.class),
                rs.getString("zone_name"),
                rs.getString("name"),
                rs.getString("category"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                rs.getString("instructions_hint")
        );
    }

    private static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusMeters = 6_371_000;
        double latDelta = Math.toRadians(lat2 - lat1);
        double lonDelta = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDelta / 2) * Math.sin(latDelta / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDelta / 2) * Math.sin(lonDelta / 2);
        return earthRadiusMeters * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private record LandmarkPoint(UUID zoneId, BigDecimal latitude, BigDecimal longitude) {
    }

    private record FeeRule(long feePesewas, int walkMinutes) {
    }
}
