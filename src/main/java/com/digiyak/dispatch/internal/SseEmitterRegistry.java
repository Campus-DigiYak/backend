package com.digiyak.dispatch.internal;

import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.delivery.DeliveryModuleApi.OpenDelivery;
import com.digiyak.delivery.domain.DeliveryEvents.DeliveryCancelledEvent;
import com.digiyak.delivery.domain.DeliveryEvents.DeliveryCompletedEvent;
import com.digiyak.delivery.domain.DeliveryEvents.DeliveryReadyForDispatchEvent;
import com.digiyak.dispatch.api.DispatchDtos.RunnerAssignmentResponse;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * In-memory registry of active {@link SseEmitter} streams for live runner gig feeds and delivery tracking.
 */
@Component
public class SseEmitterRegistry {

    private static final Logger log = LoggerFactory.getLogger(SseEmitterRegistry.class);
    private static final long HEARTBEAT_SECONDS = 25L;

    private final DeliveryModuleApi deliveryModuleApi;
    private final List<SseEmitter> runnerEmitters = new CopyOnWriteArrayList<>();
    private final Map<String, List<SseEmitter>> trackingEmitters = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatExecutor;

    public SseEmitterRegistry(DeliveryModuleApi deliveryModuleApi) {
        this.deliveryModuleApi = deliveryModuleApi;
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "digiyak-sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(
                this::sendHeartbeats,
                HEARTBEAT_SECONDS,
                HEARTBEAT_SECONDS,
                TimeUnit.SECONDS
        );
    }

    @PreDestroy
    public void shutdown() {
        heartbeatExecutor.shutdownNow();
    }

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
        Runnable remove = () -> removeTrackingEmitter(key, emitter);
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
        Map<String, Object> payload = Map.of(
                "trackingCode", key,
                "status", status,
                "timestamp", Instant.now().toString()
        );
        broadcastToTrackingKey(key, "status", payload);
    }

    public void broadcastRunnerLocation(String trackingCode, BigDecimal lat, BigDecimal lng, Instant updatedAt) {
        if (trackingCode == null || lat == null || lng == null) {
            return;
        }
        String key = trackingCode.trim().toUpperCase();
        Map<String, Object> payload = Map.of(
                "trackingCode", key,
                "lat", lat,
                "lng", lng,
                "timestamp", (updatedAt != null ? updatedAt : Instant.now()).toString()
        );
        broadcastToTrackingKey(key, "location", payload);
    }

    public void broadcastAssignmentRemoved(UUID deliveryRequestId, String trackingCode) {
        if (deliveryRequestId == null || runnerEmitters.isEmpty()) {
            return;
        }
        Map<String, Object> payload = Map.of(
                "id", deliveryRequestId.toString(),
                "deliveryRequestId", deliveryRequestId.toString(),
                "trackingCode", trackingCode != null ? trackingCode : "",
                "timestamp", Instant.now().toString()
        );
        for (SseEmitter emitter : runnerEmitters) {
            if (!sendSafely(emitter, "assignment_removed", payload)) {
                runnerEmitters.remove(emitter);
            }
        }
    }

    @ApplicationModuleListener
    public void onDeliveryReady(DeliveryReadyForDispatchEvent event) {
        try {
            if (!runnerEmitters.isEmpty()) {
                OpenDelivery open = deliveryModuleApi.getOpenDelivery(event.deliveryRequestId());
                if ("FINDING_RUNNER".equals(open.status())) {
                    RunnerAssignmentResponse assignment = RunnerAssignmentResponse.from(open);
                    for (SseEmitter emitter : runnerEmitters) {
                        if (!sendSafely(emitter, "assignment", assignment)) {
                            runnerEmitters.remove(emitter);
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to broadcast ready delivery {} to runners: {}", event.deliveryRequestId(), ex.getMessage());
        }
        broadcastTrackingStatus(event.trackingCode(), "FINDING_RUNNER");
    }

    @ApplicationModuleListener
    public void onDeliveryCancelled(DeliveryCancelledEvent event) {
        broadcastAssignmentRemoved(event.deliveryRequestId(), event.trackingCode());
        broadcastTrackingStatus(event.trackingCode(), "CANCELLED");
    }

    @ApplicationModuleListener
    public void onDeliveryCompleted(DeliveryCompletedEvent event) {
        broadcastAssignmentRemoved(event.deliveryRequestId(), event.trackingCode());
        broadcastTrackingStatus(event.trackingCode(), "DELIVERED");
    }

    private void sendHeartbeats() {
        String ts = Instant.now().toString();
        for (SseEmitter emitter : runnerEmitters) {
            if (!sendSafely(emitter, "ping", Map.of("timestamp", ts))) {
                runnerEmitters.remove(emitter);
            }
        }
        trackingEmitters.forEach((key, list) -> {
            for (SseEmitter emitter : list) {
                if (!sendSafely(emitter, "ping", Map.of("timestamp", ts))) {
                    removeTrackingEmitter(key, emitter);
                }
            }
        });
    }

    private void broadcastToTrackingKey(String key, String eventName, Object payload) {
        List<SseEmitter> list = trackingEmitters.get(key);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            if (!sendSafely(emitter, eventName, payload)) {
                removeTrackingEmitter(key, emitter);
            }
        }
    }

    private void removeTrackingEmitter(String key, SseEmitter emitter) {
        trackingEmitters.computeIfPresent(key, (ignored, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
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
