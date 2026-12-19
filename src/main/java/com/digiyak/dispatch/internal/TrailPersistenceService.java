package com.digiyak.dispatch.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists sampled runner GPS fixes to {@code dispatch.delivery_trail_points} with PostGIS
 * {@code GEOMETRY(Point, 4326)} points for dispute audit without overwhelming PostgreSQL.
 */
@Service
public class TrailPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(TrailPersistenceService.class);
    private static final Duration MIN_SAMPLE_INTERVAL = Duration.ofSeconds(3);

    private final JdbcTemplate jdbcTemplate;
    private final Map<UUID, Instant> lastPersistedAt = new ConcurrentHashMap<>();

    public TrailPersistenceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public boolean recordSampledPoint(
            UUID deliveryRequestId,
            UUID runnerUserId,
            BigDecimal lat,
            BigDecimal lng,
            Instant recordedAt
    ) {
        if (deliveryRequestId == null || runnerUserId == null || lat == null || lng == null) {
            return false;
        }
        Instant timestamp = recordedAt != null ? recordedAt : Instant.now();
        Instant previous = lastPersistedAt.get(deliveryRequestId);
        if (previous != null && Duration.between(previous, timestamp).compareTo(MIN_SAMPLE_INTERVAL) < 0) {
            return false;
        }
        return persistPoint(deliveryRequestId, runnerUserId, lat, lng, timestamp);
    }

    @Transactional
    public boolean persistPoint(
            UUID deliveryRequestId,
            UUID runnerUserId,
            BigDecimal lat,
            BigDecimal lng,
            Instant recordedAt
    ) {
        Instant timestamp = recordedAt != null ? recordedAt : Instant.now();
        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO dispatch.delivery_trail_points
                        (id, delivery_request_id, runner_user_id, latitude, longitude, location, recorded_at)
                    VALUES (?, ?, ?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326), ?)
                    """,
                    UUID.randomUUID(),
                    deliveryRequestId,
                    runnerUserId,
                    lat,
                    lng,
                    lng.doubleValue(),
                    lat.doubleValue(),
                    Timestamp.from(timestamp)
            );
            lastPersistedAt.put(deliveryRequestId, timestamp);
            return true;
        } catch (Exception ex) {
            log.warn("Failed to persist GPS trail point for delivery {}: {}", deliveryRequestId, ex.getMessage());
            return false;
        }
    }

    @Transactional(readOnly = true)
    public List<TrailPointView> findTrail(UUID deliveryRequestId, int limit) {
        int clamped = Math.max(1, Math.min(limit, 200));
        return jdbcTemplate.query(
                """
                SELECT id, delivery_request_id, runner_user_id, latitude, longitude, recorded_at
                FROM dispatch.delivery_trail_points
                WHERE delivery_request_id = ?
                ORDER BY recorded_at DESC
                LIMIT ?
                """,
                (rs, rowNum) -> new TrailPointView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("delivery_request_id", UUID.class),
                        rs.getObject("runner_user_id", UUID.class),
                        rs.getBigDecimal("latitude"),
                        rs.getBigDecimal("longitude"),
                        rs.getTimestamp("recorded_at").toInstant()
                ),
                deliveryRequestId,
                clamped
        );
    }

    public record TrailPointView(
            UUID id,
            UUID deliveryRequestId,
            UUID runnerUserId,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant recordedAt
    ) {
    }
}
