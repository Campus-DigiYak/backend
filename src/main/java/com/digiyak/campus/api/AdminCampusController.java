package com.digiyak.campus.api;

import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.CreateCampusRequest;
import com.digiyak.campus.api.CampusDtos.CreateLandmarkRequest;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.internal.CampusService;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Admin REST controller for creating service areas and managing landmarks.
 */
@RestController
@Tag(name = "Admin Campus", description = "Service area and landmark management for Campus Ops & Super Admin")
public class AdminCampusController {

    private final CampusService campusService;

    public AdminCampusController(CampusService campusService) {
        this.campusService = campusService;
    }

    @PostMapping("/api/v1/admin/campuses/{campusId}/landmarks")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('CAMPUS_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Add a new landmark inside a service area")
    public LandmarkResponse createLandmark(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID campusId,
            @Valid @RequestBody CreateLandmarkRequest request
    ) {
        if (!actor.canManageCampus(campusId)) {
            throw ApiException.forbidden("FORBIDDEN_CAMPUS_SCOPE", "Cannot manage landmarks outside your assigned service area");
        }
        return campusService.createLandmark(campusId, request);
    }

    @PostMapping("/api/v1/super-admin/campuses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Create a new DigiYak service area with a default zone")
    public CampusResponse createCampus(@Valid @RequestBody CreateCampusRequest request) {
        return campusService.createCampus(request);
    }
}
