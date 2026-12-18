package com.digiyak.dispatch.api;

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
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * REST endpoint receiving runner GPS heartbeats ({@code POST /api/v1/dispatch/runners/location}).
 */
@RestController
@RequestMapping("/api/v1/dispatch/runners")
@Tag(name = "Runner Location", description = "Live GPS heartbeat ingestion for runners")
public class RunnerLocationController {

    private final Map<UUID, RunnerLocationSnapshot> latestLocations = new ConcurrentHashMap<>();

    @PostMapping("/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Update runner live GPS coordinates")
    public void updateLocation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody LocationHeartbeatRequest request
    ) {
        if (user != null) {
            latestLocations.put(
                    user.userId(),
                    new RunnerLocationSnapshot(
                            request.lat(),
                            request.lng(),
                            request.deliveryRequestId(),
                            Instant.now()
                    )
            );
        }
    }

    public RunnerLocationSnapshot getLatestLocation(UUID userId) {
        return latestLocations.get(userId);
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
