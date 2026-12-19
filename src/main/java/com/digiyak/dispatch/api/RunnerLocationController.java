package com.digiyak.dispatch.api;

import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.dispatch.internal.SseEmitterRegistry;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * REST endpoint receiving runner GPS heartbeats ({@code POST /api/v1/dispatch/runners/location})
 * and broadcasting live coordinates to active tracking viewers.
 */
@RestController
@RequestMapping("/api/v1/dispatch/runners")
@Tag(name = "Runner Location", description = "Live GPS heartbeat ingestion for runners")
public class RunnerLocationController {

    private static final Duration MAX_AGE = Duration.ofMinutes(30);
    private static final int PRUNE_EVERY_N_UPDATES = 50;

    private final DeliveryModuleApi deliveryModuleApi;
    private final SseEmitterRegistry emitterRegistry;
    private final Map<UUID, RunnerLocationSnapshot> latestLocations = new ConcurrentHashMap<>();
    private final AtomicInteger updateCounter = new AtomicInteger();

    public RunnerLocationController(
            DeliveryModuleApi deliveryModuleApi,
            SseEmitterRegistry emitterRegistry
    ) {
        this.deliveryModuleApi = deliveryModuleApi;
        this.emitterRegistry = emitterRegistry;
    }

    @PostMapping("/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Update runner live GPS coordinates")
    public void updateLocation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody LocationHeartbeatRequest request
    ) {
        if (user == null) {
            return;
        }
        Instant now = Instant.now();
        latestLocations.put(
                user.userId(),
                new RunnerLocationSnapshot(
                        request.lat(),
                        request.lng(),
                        request.deliveryRequestId(),
                        now
                )
        );
        if (updateCounter.incrementAndGet() % PRUNE_EVERY_N_UPDATES == 0) {
            Instant cutoff = now.minus(MAX_AGE);
            latestLocations.entrySet().removeIf(entry -> entry.getValue().updatedAt().isBefore(cutoff));
        }

        if (request.deliveryRequestId() != null) {
            deliveryModuleApi.listAssignedToRunner(user.userId()).stream()
                    .filter(d -> request.deliveryRequestId().equals(d.id()))
                    .findFirst()
                    .ifPresent(assigned -> emitterRegistry.broadcastRunnerLocation(
                            assigned.trackingCode(),
                            request.lat(),
                            request.lng(),
                            now
                    ));
        }
    }

    public RunnerLocationSnapshot getLatestLocation(UUID userId) {
        RunnerLocationSnapshot snapshot = latestLocations.get(userId);
        if (snapshot == null) {
            return null;
        }
        if (snapshot.updatedAt().isBefore(Instant.now().minus(MAX_AGE))) {
            latestLocations.remove(userId, snapshot);
            return null;
        }
        return snapshot;
    }

    public record LocationHeartbeatRequest(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal lat,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal lng,
            UUID deliveryRequestId
    ) {
    }

    public record RunnerLocationSnapshot(
            BigDecimal lat,
            BigDecimal lng,
            UUID deliveryRequestId,
            Instant updatedAt
    ) {
    }
}
