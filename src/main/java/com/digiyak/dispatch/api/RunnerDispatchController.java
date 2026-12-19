package com.digiyak.dispatch.api;

import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.delivery.DeliveryModuleApi.HandoffPaymentInfo;
import com.digiyak.dispatch.api.DispatchDtos.RunnerAssignmentResponse;
import com.digiyak.dispatch.internal.SseEmitterRegistry;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * Dispatch endpoints for listing open deliveries and claiming/completing gigs across Ghana.
 * Any authenticated user can act as a runner or sender without role barriers.
 */
@RestController
@RequestMapping("/api/v1/dispatch/assignments")
@Tag(name = "Dispatch", description = "Open delivery gigs and runner lifecycle actions")
public class RunnerDispatchController {

    private final DeliveryModuleApi deliveryModuleApi;
    private final SseEmitterRegistry emitterRegistry;

    public RunnerDispatchController(
            DeliveryModuleApi deliveryModuleApi,
            SseEmitterRegistry emitterRegistry
    ) {
        this.deliveryModuleApi = deliveryModuleApi;
        this.emitterRegistry = emitterRegistry;
    }

    @GetMapping("/open")
    @Operation(summary = "List open deliveries available for pickup across Ghana")
    public List<RunnerAssignmentResponse> listOpenAssignments() {
        return deliveryModuleApi.listAllOpenDeliveries().stream()
                .map(RunnerAssignmentResponse::from)
                .toList();
    }

    @GetMapping("/mine")
    @Operation(summary = "List active deliveries currently claimed by the authenticated runner")
    public List<RunnerAssignmentResponse> listMyAssignments(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return deliveryModuleApi.listAssignedToRunner(user.userId()).stream()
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
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastAssignmentRemoved(response.deliveryRequestId(), response.trackingCode());
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        return response;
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
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        return response;
    }

    @PostMapping("/{assignmentId}/handoff-payment")
    @Operation(summary = "Request Pay-After-Delivery MoMo handoff payment")
    public HandoffPaymentInfo requestHandoffPayment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID assignmentId
    ) {
        HandoffPaymentInfo info = deliveryModuleApi.requestHandoffPayment(assignmentId, user.userId());
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        return info;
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
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastAssignmentRemoved(response.deliveryRequestId(), response.trackingCode());
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        return response;
    }

    public record PickupRequest(String pickupCode, String pickupPhotoUrl) {
    }

    public record CompleteRequest(String deliveryPin, Boolean cashCollected, String dropoffPhotoUrl) {
    }
}
