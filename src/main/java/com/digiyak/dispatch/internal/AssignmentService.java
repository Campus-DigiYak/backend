package com.digiyak.dispatch.internal;

import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.delivery.DeliveryModuleApi.HandoffPaymentInfo;
import com.digiyak.dispatch.api.DispatchDtos.RunnerAssignmentResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Coordinates runner gig discovery, atomic claiming, pickup/handoff/completion delegation
 * to {@link DeliveryModuleApi}, and real-time SSE + Redis Pub/Sub fan-out.
 */
@Service
public class AssignmentService {

    private final DeliveryModuleApi deliveryModuleApi;
    private final SseEmitterRegistry emitterRegistry;
    private final RedisPubSubBroadcaster pubSubBroadcaster;

    public AssignmentService(
            DeliveryModuleApi deliveryModuleApi,
            SseEmitterRegistry emitterRegistry,
            RedisPubSubBroadcaster pubSubBroadcaster
    ) {
        this.deliveryModuleApi = deliveryModuleApi;
        this.emitterRegistry = emitterRegistry;
        this.pubSubBroadcaster = pubSubBroadcaster;
    }

    public List<RunnerAssignmentResponse> listOpenAssignments() {
        return deliveryModuleApi.listAllOpenDeliveries().stream()
                .map(RunnerAssignmentResponse::from)
                .toList();
    }

    public List<RunnerAssignmentResponse> listMyAssignments(UUID runnerUserId) {
        return deliveryModuleApi.listAssignedToRunner(runnerUserId).stream()
                .map(RunnerAssignmentResponse::from)
                .toList();
    }

    public RunnerAssignmentResponse claimAssignment(UUID assignmentId, UUID runnerUserId) {
        deliveryModuleApi.markRunnerAssigned(assignmentId, runnerUserId);
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastAssignmentRemoved(response.deliveryRequestId(), response.trackingCode());
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        pubSubBroadcaster.publishAssignmentRemoved(response.deliveryRequestId(), response.trackingCode());
        pubSubBroadcaster.publishTrackingStatus(response.trackingCode(), response.status());
        return response;
    }

    public RunnerAssignmentResponse pickupAssignment(
            UUID assignmentId,
            UUID runnerUserId,
            String pickupCode,
            String pickupPhotoUrl
    ) {
        deliveryModuleApi.markPickedUp(assignmentId, runnerUserId, pickupCode, pickupPhotoUrl);
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        pubSubBroadcaster.publishTrackingStatus(response.trackingCode(), response.status());
        return response;
    }

    public HandoffPaymentInfo requestHandoffPayment(UUID assignmentId, UUID runnerUserId) {
        HandoffPaymentInfo info = deliveryModuleApi.requestHandoffPayment(assignmentId, runnerUserId);
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        pubSubBroadcaster.publishTrackingStatus(response.trackingCode(), response.status());
        return info;
    }

    public RunnerAssignmentResponse completeAssignment(
            UUID assignmentId,
            UUID runnerUserId,
            String deliveryPin,
            boolean cashCollected,
            String dropoffPhotoUrl
    ) {
        deliveryModuleApi.completeDelivery(assignmentId, runnerUserId, deliveryPin, cashCollected, dropoffPhotoUrl);
        RunnerAssignmentResponse response = RunnerAssignmentResponse.from(
                deliveryModuleApi.getOpenDelivery(assignmentId)
        );
        emitterRegistry.broadcastAssignmentRemoved(response.deliveryRequestId(), response.trackingCode());
        emitterRegistry.broadcastTrackingStatus(response.trackingCode(), response.status());
        pubSubBroadcaster.publishAssignmentRemoved(response.deliveryRequestId(), response.trackingCode());
        pubSubBroadcaster.publishTrackingStatus(response.trackingCode(), response.status());
        return response;
    }
}
