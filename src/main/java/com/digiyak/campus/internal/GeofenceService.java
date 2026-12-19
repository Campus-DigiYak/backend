package com.digiyak.campus.internal;

import com.digiyak.shared.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Geospatial validation service verifying landmarks, zones, and PostGIS distance/containment checks.
 */
@Service
@Transactional(readOnly = true)
public class GeofenceService {

    private final JdbcTemplate jdbcTemplate;

    public GeofenceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public LandmarkPoint requirePoint(
            UUID campusId,
            UUID landmarkId,
            BigDecimal latitude,
            BigDecimal longitude,
            String label
    ) {
        if (landmarkId != null) {
            List<LandmarkPoint> points = jdbcTemplate.query(
                    """
                    SELECT zone_id, latitude, longitude
                    FROM campus.campus_landmarks
                    WHERE id = ? AND campus_id = ? AND active = TRUE
                    """,
                    (rs, rowNum) -> new LandmarkPoint(
                            rs.getObject("zone_id", UUID.class),
                            rs.getBigDecimal("latitude"),
                            rs.getBigDecimal("longitude")
                    ),
                    landmarkId,
                    campusId
            );
            if (points.isEmpty()) {
                throw ApiException.badRequest(
                        "LANDMARK_OUTSIDE_CAMPUS",
                        "The selected " + label + " landmark is not in this service area"
                );
            }
            return points.get(0);
        }
        if (latitude == null || longitude == null) {
            throw ApiException.badRequest("LOCATION_REQUIRED", "Provide a landmark or coordinates for " + label);
        }
        validateCoordinates(latitude, longitude, label);
        return new LandmarkPoint(null, latitude, longitude);
    }

    public void validateLandmarkZone(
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
            validateCoordinates(latitude, longitude, label);
            Integer validZones = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM campus.campus_zones WHERE id = ? AND campus_id = ? AND active = TRUE",
                    Integer.class,
                    zoneId,
                    campusId
            );
            if (validZones == null || validZones != 1) {
                throw ApiException.badRequest(
                        "ZONE_NOT_FOUND",
                        "The selected " + label + " zone does not belong to this service area"
                );
            }
            return;
        }
        if (latitude == null || longitude == null) {
            throw ApiException.badRequest("LOCATION_REQUIRED", "Provide coordinates for " + label);
        }
        validateCoordinates(latitude, longitude, label);
        Integer matches = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM campus.campus_landmarks
                WHERE id = ? AND campus_id = ? AND zone_id = ? AND active = TRUE
                  AND latitude BETWEEN ? - 0.000050 AND ? + 0.000050
                  AND longitude BETWEEN ? - 0.000050 AND ? + 0.000050
                """,
                Integer.class,
                landmarkId,
                campusId,
                zoneId,
                latitude,
                latitude,
                longitude,
                longitude
        );
        if (matches == null || matches != 1) {
            throw ApiException.badRequest(
                    "LANDMARK_ZONE_MISMATCH",
                    "The selected " + label + " landmark does not belong to the supplied service zone"
            );
        }
    }

    /** Computes geodesic distance in meters using PostGIS {@code ST_DistanceSphere}. */
    public long sphereDistanceMeters(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        Double meters = jdbcTemplate.queryForObject(
                """
                SELECT ST_DistanceSphere(
                    ST_SetSRID(ST_MakePoint(?, ?), 4326),
                    ST_SetSRID(ST_MakePoint(?, ?), 4326)
                )
                """,
                Double.class,
                lng1.doubleValue(),
                lat1.doubleValue(),
                lng2.doubleValue(),
                lat2.doubleValue()
        );
        return meters != null ? Math.round(meters) : 0L;
    }

    /** Returns true if a pin falls inside a PostGIS polygon WKT ({@code ST_Contains}). */
    public boolean isPointInsidePolygonWkt(BigDecimal lat, BigDecimal lng, String polygonWkt) {
        Boolean inside = jdbcTemplate.queryForObject(
                """
                SELECT ST_Contains(
                    ST_GeomFromText(?, 4326),
                    ST_SetSRID(ST_MakePoint(?, ?), 4326)
                )
                """,
                Boolean.class,
                polygonWkt,
                lng.doubleValue(),
                lat.doubleValue()
        );
        return Boolean.TRUE.equals(inside);
    }

    private static void validateCoordinates(BigDecimal lat, BigDecimal lng, String label) {
        double latVal = lat.doubleValue();
        double lngVal = lng.doubleValue();
        if (latVal < -90.0 || latVal > 90.0 || lngVal < -180.0 || lngVal > 180.0) {
            throw ApiException.badRequest("INVALID_COORDINATES", "Invalid coordinates for " + label);
        }
    }

    public record LandmarkPoint(UUID zoneId, BigDecimal latitude, BigDecimal longitude) {
    }
}
