package com.digiyak;

import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.CreateCampusRequest;
import com.digiyak.campus.api.CampusDtos.CreateLandmarkRequest;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.internal.CampusService;
import com.digiyak.campus.internal.GeofenceService;
import com.digiyak.shared.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live PostGIS integration tests covering landmark/zone validation, coordinate bounds,
 * {@code ST_DistanceSphere}, {@code ST_Contains} polygon geofencing, and server-side quotes.
 */
@SpringBootTest
class GeofenceValidationIT {

    private static final String ACCRA_POLYGON_WKT =
            "POLYGON((-0.25 5.50, -0.10 5.50, -0.10 5.70, -0.25 5.70, -0.25 5.50))";

    @Autowired
    private CampusService campusService;

    @Autowired
    private GeofenceService geofenceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<UUID> createdCampusIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (UUID campusId : createdCampusIds) {
            jdbcTemplate.update("DELETE FROM campus.campuses WHERE id = ?", campusId);
        }
        if (!createdCampusIds.isEmpty()) {
            createdCampusIds.clear();
            campusService.invalidateCaches();
        }
    }

    @Test
    void validatesSeededLandmarksAndComputesPostgisDistanceAndWeightQuote() {
        CampusResponse gh = requireGhanaHub();
        CampusMapDataResponse mapData = campusService.getMapData(gh.id());
        assertThat(mapData.landmarks()).hasSizeGreaterThanOrEqualTo(2);

        LandmarkResponse first = mapData.landmarks().get(0);
        LandmarkResponse second = mapData.landmarks().get(1);

        geofenceService.validateLandmarkZone(
                gh.id(),
                first.id(),
                BigDecimal.valueOf(first.lat()),
                BigDecimal.valueOf(first.lng()),
                first.zoneId(),
                "pickup"
        );

        // Accra Central (Makola) -> East Legon (A&C Mall) is ~11.2 km
        long distanceMeters = geofenceService.sphereDistanceMeters(
                new BigDecimal("5.548600"),
                new BigDecimal("-0.207400"),
                new BigDecimal("5.635800"),
                new BigDecimal("-0.155800")
        );
        assertThat(distanceMeters).isBetween(10_500L, 12_000L);

        QuoteResponse lightQuote = campusService.quoteResponse(
                gh.id(),
                first.id(),
                second.id(),
                null,
                null,
                null,
                null,
                1.0
        );
        QuoteResponse heavyQuote = campusService.quoteResponse(
                gh.id(),
                first.id(),
                second.id(),
                null,
                null,
                null,
                null,
                3.0
        );
        assertThat(heavyQuote.deliveryFeePesewas() - lightQuote.deliveryFeePesewas()).isEqualTo(400L);
        assertThat(lightQuote.runnerPayoutPesewas() + lightQuote.platformCutPesewas())
                .isEqualTo(lightQuote.deliveryFeePesewas());
    }

    @Test
    void rejectsDropoffOutsideCampusPolygonAndMismatchedZoneOrCampus() {
        CampusResponse gh = requireGhanaHub();
        CampusMapDataResponse mapData = campusService.getMapData(gh.id());
        LandmarkResponse first = mapData.landmarks().get(0);

        // East Legon falls inside Greater Accra bounding polygon; Kumasi Adum falls outside.
        assertThat(geofenceService.isPointInsidePolygonWkt(
                new BigDecimal("5.635800"),
                new BigDecimal("-0.155800"),
                ACCRA_POLYGON_WKT
        )).isTrue();
        assertThat(geofenceService.isPointInsidePolygonWkt(
                new BigDecimal("6.688500"),
                new BigDecimal("-1.624400"),
                ACCRA_POLYGON_WKT
        )).isFalse();

        // Out-of-bounds coordinates
        assertThatThrownBy(() -> geofenceService.validateLandmarkZone(
                gh.id(),
                null,
                new BigDecimal("95.000000"),
                new BigDecimal("-0.155800"),
                first.zoneId(),
                "drop-off"
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_COORDINATES");

        // Tampered coordinates for an existing landmark
        assertThatThrownBy(() -> geofenceService.validateLandmarkZone(
                gh.id(),
                first.id(),
                BigDecimal.valueOf(first.lat() + 0.01),
                BigDecimal.valueOf(first.lng()),
                first.zoneId(),
                "drop-off"
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("LANDMARK_ZONE_MISMATCH");

        // Wrong zone UUID
        assertThatThrownBy(() -> geofenceService.validateLandmarkZone(
                gh.id(),
                first.id(),
                BigDecimal.valueOf(first.lat()),
                BigDecimal.valueOf(first.lng()),
                UUID.randomUUID(),
                "drop-off"
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("LANDMARK_ZONE_MISMATCH");

        // Identical pickup & drop-off rejected
        assertThatThrownBy(() -> campusService.quoteResponse(
                gh.id(),
                first.id(),
                first.id(),
                null,
                null,
                null,
                null,
                1.0
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("SAME_DELIVERY_LOCATION");

        // Landmark belonging to a different service area rejected
        String tempCode = "IT" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        CampusResponse foreignCampus = campusService.createCampus(new CreateCampusRequest(
                tempCode,
                "IT Foreign Campus",
                6.6885,
                -1.6244,
                1500,
                1000
        ));
        createdCampusIds.add(foreignCampus.id());
        LandmarkResponse foreignLandmark = campusService.createLandmark(
                foreignCampus.id(),
                new CreateLandmarkRequest(
                        "IT Foreign Hub",
                        "LANDMARK",
                        null,
                        6.6885,
                        -1.6244,
                        "Temp test landmark"
                )
        );
        assertThatThrownBy(() -> geofenceService.requirePoint(
                gh.id(),
                foreignLandmark.id(),
                null,
                null,
                "drop-off"
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("LANDMARK_OUTSIDE_CAMPUS");
    }

    private CampusResponse requireGhanaHub() {
        return campusService.listActiveCampuses().stream()
                .filter(c -> "GH".equalsIgnoreCase(c.code()))
                .findFirst()
                .orElseGet(() -> campusService.listActiveCampuses().get(0));
    }
}
