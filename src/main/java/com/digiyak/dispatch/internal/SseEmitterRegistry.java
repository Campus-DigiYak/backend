package com.digiyak.dispatch.internal;

import com.digiyak.delivery.domain.DeliveryEvents.DeliveryReadyForDispatchEvent;
import com.digiyak.dispatch.api.DispatchDtos.RunnerAssignmentResponse;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-memory registry of active {@link SseEmitter} streams for live runner gig feeds and delivery tracking.
 */
@Component
public class SseEmitterRegistry {

    private final List<SseEmitter> runnerEmitters = new CopyOnWriteArrayList<>();
    private final Map<String, List<SseEmitter>> trackingEmitters = new ConcurrentHashMap<>();

    public SseEmitter registerRunner() {
        SseEmitter emitter = new SseEmitter(0L);
        runnerEmitters.add(emitter);
        emitter.onCompletion(() -> runnerEmitters.remove(emitter));
        emitter.onTimeout(() -> runnerEmitters.remove(emitter));
        emitter.onError(ex -> runnerEmitters.remove(emitter));
        sendSafely(emitter, "connected", Map.of("status", "connected", "timestamp", Instant.now().toString()));
        return emitter;
    }

    public SseEmitter registerTracking(String trackingCode) {
        String key = trackingCode.trim().toUpperCase();
        SseEmitter emitter = new SseEmitter(0L);
        trackingEmitters.computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable remove = () -> {
            List<SseEmitter> list = trackingEmitters.get(key);
            if (list != null) {
                list.remove(emitter);
            }
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(ex -> remove.run());
        sendSafely(emitter, "connected", Map.of("trackingCode", key, "timestamp", Instant.now().toString()));
        return emitter;
    }

    public void broadcastTrackingStatus(String trackingCode, String status) {
        if (trackingCode == null || status == null) {
            return;
        }
        String key = trackingCode.trim().toUpperCase();
        List<SseEmitter> list = trackingEmitters.get(key);
        if (list == null || list.isEmpty()) {
            return;
        }
        Map<String, Object> payload = Map.of(
                "trackingCode", key,
                "status", status,
                "timestamp", Instant.now().toString()
        );
        for (SseEmitter emitter : list) {
            if (!sendSafely(emitter, "status", payload)) {
                list.remove(emitter);
            }
        }
    }

    @ApplicationModuleListener
    public void onDeliveryReady(DeliveryReadyForDispatchEvent event) {
        if (runnerEmitters.isEmpty()) {
            return;
        }
        double pLat = event.pickupLat() != null ? event.pickupLat().doubleValue() : 0.0;
        double pLng = event.pickupLng() != null ? event.pickupLng().doubleValue() : 0.0;
        double dLat = event.dropoffLat() != null ? event.dropoffLat().doubleValue() : 0.0;
        double dLng = event.dropoffLng() != null ? event.dropoffLng().doubleValue() : 0.0;
        double distance = Math.hypot(dLat - pLat, dLng - pLng) * 111_000.0;
        long platformCut = Math.round(event.runnerPayoutPesewas() * 15.0 / 85.0);
        RunnerAssignmentResponse assignment = new RunnerAssignmentResponse(
                event.deliveryRequestId(),
                event.deliveryRequestId(),
                event.trackingCode(),
                event.campusId(),
                "STUDENT_P2P",
                "OTHER",
                "",
                event.paymentMethod().name(),
                "FINDING_RUNNER",
                event.runnerPayoutPesewas() + platformCut,
                event.runnerPayoutPesewas(),
                platformCut,
                Math.max(5, (int) Math.ceil(distance / 400.0)),
                (int) Math.ceil(distance),
                event.pickupLabel(),
                event.pickupLat(),
                event.pickupLng(),
                event.dropoffLabel(),
                event.dropoffLat(),
                event.dropoffLng(),
                "",
                "",
                event.occurredAt()
        );
        for (SseEmitter emitter : runnerEmitters) {
            if (!sendSafely(emitter, "assignment", assignment)) {
                runnerEmitters.remove(emitter);
            }
        }
        broadcastTrackingStatus(event.trackingCode(), "FINDING_RUNNER");
    }

    private boolean sendSafely(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
            return true;
        } catch (IOException | IllegalStateException ex) {
            emitter.complete();
            return false;
        }
    }
}
