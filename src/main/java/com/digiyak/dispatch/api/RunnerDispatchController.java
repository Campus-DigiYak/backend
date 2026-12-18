package com.digiyak.dispatch.api;

import com.digiyak.campus.CampusModuleApi;
import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.delivery.DeliveryModuleApi.OpenDelivery;
import com.digiyak.dispatch.api.DispatchDtos.RunnerAssignmentResponse;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Dispatch endpoints for listing open deliveries and claiming/completing gigs.
 * Any authenticated user can act as a runner or customer without role barriers.
 */
@RestController
@RequestMapping("/api/v1/dispatch/assignments")
@Tag(name = "Dispatch", description = "Open delivery gigs and runner lifecycle actions")
public class RunnerDispatchController {

    private final DeliveryModuleApi deliveryModuleApi;
    private final CampusModuleApi campusModuleApi;
    private final JdbcTemplate jdbcTemplate;

    public RunnerDispatchController(
            DeliveryModuleApi deliveryModuleApi,
            CampusModuleApi campusModuleApi,
            JdbcTemplate jdbcTemplate
    ) {
        this.deliveryModuleApi = deliveryModuleApi;
        this.campusModuleApi = campusModuleApi;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/open")
    @Operation(summary = "List open deliveries available for pickup across Ghana")
    public List<RunnerAssignmentResponse> listOpenAssignments(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        UUID campusId = user.campusId();
        if (campusId == null) {
            List<UUID> ids = jdbcTemplate.queryForList(
                    "SELECT id FROM campus.campuses WHERE active = TRUE ORDER BY name LIMIT 1",
                    UUID.class
            );
            if (ids.isEmpty()) {
                return List.of();
            }
            campusId = ids.get(0);
        }
        return deliveryModuleApi.listOpenDeliveries(campusId).stream()
                .map(RunnerAssignmentResponse::from)
                .toList();
    }

    @PostMapping("/{assignmentId}/claim")
    @Operation(summary = "Claim an open delivery assignment")
    public RunnerAssignmentResponse claimAssignment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID assignmentId
    ) {
        deliveryModuleApi.markRunnerAssigned(assignmentId, user.userId());
        return findAssignment(assignmentId, user.campusId());
    }

    @PostMapping("/{assignmentId}/pickup")
    @Operation(summary = "Confirm package pickup with 4-digit pickup code")
    public RunnerAssignmentResponse pickupAssignment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID assignmentId,
            @RequestBody(required = false) PickupRequest request
    ) {
        String code = request != null && request.pickupCode() != null ? request.pickupCode() : "";
        String photo = request != null ? request.pickupPhotoUrl() : null;
        deliveryModuleApi.markPickedUp(assignmentId, user.userId(), code, photo);
        return findAssignment(assignmentId, user.campusId());
    }

    @PostMapping("/{assignmentId}/complete")
    @Operation(summary = "Complete delivery with 4-digit delivery PIN")
    public RunnerAssignmentResponse completeAssignment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID assignmentId,
            @RequestBody(required = false) CompleteRequest request
    ) {
        String pin = request != null && request.deliveryPin() != null ? request.deliveryPin() : "";
        boolean cashCollected = request != null && Boolean.TRUE.equals(request.cashCollected());
        String photo = request != null ? request.dropoffPhotoUrl() : null;
        deliveryModuleApi.completeDelivery(assignmentId, user.userId(), pin, cashCollected, photo);
        return findAssignment(assignmentId, user.campusId());
    }

    private RunnerAssignmentResponse findAssignment(UUID assignmentId, UUID fallbackCampusId) {
        var summary = deliveryModuleApi.getSummary(assignmentId);
        UUID campusId = summary.campusId() != null ? summary.campusId() : fallbackCampusId;
        return deliveryModuleApi.listOpenDeliveries(campusId).stream()
                .filter(d -> d.id().equals(assignmentId))
                .findFirst()
                .map(RunnerAssignmentResponse::from)
                .orElseGet(() -> new RunnerAssignmentResponse(
                        summary.id(),
                        summary.id(),
                        summary.trackingCode(),
                        summary.campusId(),
                        null,
                        null,
                        null,
                        summary.paymentMethod().name(),
                        summary.status().name(),
                        summary.deliveryFeePesewas(),
                        summary.runnerPayoutPesewas(),
                        summary.platformCutPesewas(),
                        10,
                        1000,
                        "Pickup",
                        java.math.BigDecimal.ZERO,
                        java.math.BigDecimal.ZERO,
                        "Dropoff",
                        java.math.BigDecimal.ZERO,
                        java.math.BigDecimal.ZERO,
                        "",
                        "",
                        java.time.Instant.now()
                ));
    }

    public record PickupRequest(String pickupCode, String pickupPhotoUrl) {
    }

    public record CompleteRequest(String deliveryPin, Boolean cashCollected, String dropoffPhotoUrl) {
    }
}
