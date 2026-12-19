package com.digiyak.dispatch.api;

import com.digiyak.dispatch.internal.SseEmitterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events (SSE) streaming controller pushing live runner updates
 * and delivery tracking events.
 */
@RestController
@RequestMapping("/api/v1/stream")
@Tag(name = "Live Streams", description = "SSE streams for runner gig alerts and delivery tracking")
public class TrackingStreamController {

    private final SseEmitterRegistry emitterRegistry;

    public TrackingStreamController(SseEmitterRegistry emitterRegistry) {
        this.emitterRegistry = emitterRegistry;
    }

    @GetMapping(value = "/runner/assignments", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "SSE stream for runner open assignment alerts")
    public SseEmitter streamRunnerAssignments() {
        return emitterRegistry.registerRunner();
    }

    @GetMapping(value = "/deliveries/{trackingCode}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "SSE stream for live delivery tracking updates")
    public SseEmitter streamDeliveryTracking(@PathVariable String trackingCode) {
        return emitterRegistry.registerTracking(trackingCode);
    }
}
