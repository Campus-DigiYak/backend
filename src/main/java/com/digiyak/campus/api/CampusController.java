package com.digiyak.campus.api;

import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.internal.CampusService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Public read endpoints for active service areas, map data, landmarks, and quotes.
 */
@RestController
@RequestMapping("/api/v1/campuses")
public class CampusController {

    private static final CacheControl PUBLIC_READ_CACHE = CacheControl.maxAge(60, TimeUnit.SECONDS).cachePublic();

    private final CampusService campusService;

    public CampusController(CampusService campusService) {
        this.campusService = campusService;
    }

    @GetMapping
    public ResponseEntity<List<CampusResponse>> listActiveCampuses() {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_READ_CACHE)
                .body(campusService.listActiveCampuses());
    }

    @GetMapping("/{campusId}/map-data")
    public ResponseEntity<CampusMapDataResponse> mapData(@PathVariable UUID campusId) {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_READ_CACHE)
                .body(campusService.getMapData(campusId));
    }

    @GetMapping("/{campusId}/landmarks")
    public ResponseEntity<List<LandmarkResponse>> landmarks(
            @PathVariable UUID campusId,
            @RequestParam(required = false) String category
    ) {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_READ_CACHE)
                .body(campusService.getLandmarks(campusId, category));
    }

    @GetMapping("/{campusId}/quote")
    public QuoteResponse quote(
            @PathVariable UUID campusId,
            @RequestParam(required = false) UUID pickupLandmarkId,
            @RequestParam(required = false) UUID dropoffLandmarkId,
            @RequestParam(required = false) BigDecimal pickupLat,
            @RequestParam(required = false) BigDecimal pickupLng,
            @RequestParam(required = false) BigDecimal dropoffLat,
            @RequestParam(required = false) BigDecimal dropoffLng,
            @RequestParam(required = false) Double weightKg
    ) {
        return campusService.quoteResponse(
                campusId, pickupLandmarkId, dropoffLandmarkId,
                pickupLat, pickupLng, dropoffLat, dropoffLng, weightKg
        );
    }
}
