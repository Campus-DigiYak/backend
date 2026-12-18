package com.digiyak.campus.api;

import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.internal.CampusService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public read endpoint for active campuses.
 */
@RestController
@RequestMapping("/api/v1/campuses")
public class CampusController {

    private final CampusService campusService;

    public CampusController(CampusService campusService) {
        this.campusService = campusService;
    }

    @GetMapping
    public List<CampusResponse> listActiveCampuses() {
        return campusService.listActiveCampuses();
    }

    @GetMapping("/{campusId}/map-data")
    public CampusMapDataResponse mapData(@PathVariable UUID campusId) {
        return campusService.getMapData(campusId);
    }

    @GetMapping("/{campusId}/landmarks")
    public List<LandmarkResponse> landmarks(
            @PathVariable UUID campusId,
            @RequestParam(required = false) String category
    ) {
        return campusService.getLandmarks(campusId, category);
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
