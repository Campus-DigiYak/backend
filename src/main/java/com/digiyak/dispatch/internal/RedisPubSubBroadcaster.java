package com.digiyak.dispatch.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Redis Pub/Sub broadcaster fanning out live GPS coordinates and assignment events across
 * horizontally scaled backend instances. Non-fatal if Redis is unavailable in local unit runs.
 */
@Component
public class RedisPubSubBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(RedisPubSubBroadcaster.class);
    public static final String TRACKING_CHANNEL_PREFIX = "digiyak:events:tracking:";
    public static final String RUNNER_CHANNEL = "digiyak:events:runners";

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectMapper objectMapper;

    public RedisPubSubBroadcaster(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectMapper objectMapper
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.objectMapper = objectMapper;
    }

    public void publishRunnerLocation(String trackingCode, BigDecimal lat, BigDecimal lng, Instant updatedAt) {
        if (trackingCode == null || lat == null || lng == null) {
            return;
        }
        String key = trackingCode.trim().toUpperCase();
        publish(
                TRACKING_CHANNEL_PREFIX + key,
                Map.of(
                        "event", "location",
                        "trackingCode", key,
                        "lat", lat,
                        "lng", lng,
                        "timestamp", (updatedAt != null ? updatedAt : Instant.now()).toString()
                )
        );
    }

    public void publishTrackingStatus(String trackingCode, String status) {
        if (trackingCode == null || status == null) {
            return;
        }
        String key = trackingCode.trim().toUpperCase();
        publish(
                TRACKING_CHANNEL_PREFIX + key,
                Map.of(
                        "event", "status",
                        "trackingCode", key,
                        "status", status,
                        "timestamp", Instant.now().toString()
                )
        );
    }

    public void publishAssignmentRemoved(UUID deliveryRequestId, String trackingCode) {
        if (deliveryRequestId == null) {
            return;
        }
        publish(
                RUNNER_CHANNEL,
                Map.of(
                        "event", "assignment_removed",
                        "deliveryRequestId", deliveryRequestId.toString(),
                        "trackingCode", trackingCode != null ? trackingCode : "",
                        "timestamp", Instant.now().toString()
                )
        );
    }

    private void publish(String channel, Map<String, Object> payload) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            redis.convertAndSend(channel, json);
        } catch (Exception ex) {
            log.debug("Redis Pub/Sub publish skipped for channel {}: {}", channel, ex.getMessage());
        }
    }
}
