package com.digiyak.dispatch.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Redis GEO service ({@code GEOADD}/{@code GEOSEARCH}) tracking nearby online runners
 * in memory per service area without querying PostgreSQL on every GPS tick.
 */
@Service
public class RedisGeoRunnerService {

    private static final Logger log = LoggerFactory.getLogger(RedisGeoRunnerService.class);
    private static final String KEY_PREFIX = "digiyak:geo:runners:";
    private static final Duration KEY_TTL = Duration.ofHours(6);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public RedisGeoRunnerService(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplateProvider = redisTemplateProvider;
    }

    public void updateRunnerLocation(UUID campusId, UUID runnerUserId, BigDecimal lat, BigDecimal lng) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null || campusId == null || runnerUserId == null || lat == null || lng == null) {
            return;
        }
        String key = geoKey(campusId);
        try {
            // Redis GEO expects (longitude, latitude) ordering.
            redis.opsForGeo().add(key, new Point(lng.doubleValue(), lat.doubleValue()), runnerUserId.toString());
            redis.expire(key, KEY_TTL);
        } catch (Exception ex) {
            log.debug("Redis GEO update skipped for runner {}: {}", runnerUserId, ex.getMessage());
        }
    }

    public void removeRunner(UUID campusId, UUID runnerUserId) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null || campusId == null || runnerUserId == null) {
            return;
        }
        try {
            redis.opsForGeo().remove(geoKey(campusId), runnerUserId.toString());
        } catch (Exception ex) {
            log.debug("Redis GEO remove skipped for runner {}: {}", runnerUserId, ex.getMessage());
        }
    }

    public List<NearbyRunner> findNearbyRunners(
            UUID campusId,
            BigDecimal lat,
            BigDecimal lng,
            double radiusKm,
            int limit
    ) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null || campusId == null || lat == null || lng == null) {
            return List.of();
        }
        double clampedRadius = Math.max(0.1, Math.min(radiusKm, 50.0));
        int clampedLimit = Math.max(1, Math.min(limit, 50));
        try {
            GeoResults<GeoLocation<String>> results = redis.opsForGeo().search(
                    geoKey(campusId),
                    GeoReference.fromCoordinate(lng.doubleValue(), lat.doubleValue()),
                    new Distance(clampedRadius, Metrics.KILOMETERS),
                    GeoSearchCommandArgs.newGeoSearchArgs()
                            .includeDistance()
                            .includeCoordinates()
                            .sortAscending()
                            .limit(clampedLimit)
            );
            if (results == null) {
                return List.of();
            }
            return results.getContent().stream()
                    .map(RedisGeoRunnerService::toNearbyRunner)
                    .filter(r -> r != null)
                    .toList();
        } catch (Exception ex) {
            log.debug("Redis GEO search unavailable for campus {}: {}", campusId, ex.getMessage());
            return List.of();
        }
    }

    private static NearbyRunner toNearbyRunner(GeoResult<GeoLocation<String>> result) {
        GeoLocation<String> content = result.getContent();
        if (content == null || content.getName() == null) {
            return null;
        }
        Point point = content.getPoint();
        Distance distance = result.getDistance();
        try {
            return new NearbyRunner(
                    UUID.fromString(content.getName()),
                    point != null ? point.getY() : 0.0,
                    point != null ? point.getX() : 0.0,
                    distance != null ? distance.getValue() : 0.0
            );
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String geoKey(UUID campusId) {
        return KEY_PREFIX + campusId;
    }

    public record NearbyRunner(UUID runnerUserId, double lat, double lng, double distanceKm) {
    }
}
