package com.digiyak.campus.internal;

import com.digiyak.campus.CampusModuleApi;
import com.digiyak.campus.CampusModuleApi.DeliveryQuote;
import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.CampusZoneResponse;
import com.digiyak.campus.api.CampusDtos.CreateCampusRequest;
import com.digiyak.campus.api.CampusDtos.CreateLandmarkRequest;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.domain.Campus;
import com.digiyak.shared.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Transactional(readOnly = true)
public class CampusService implements CampusModuleApi {

    private static final long CACHE_TTL_MS = 60_000L;

    private static final String LANDMARK_SELECT = """
            SELECT l.id, l.campus_id, l.zone_id, z.name AS zone_name, l.name, l.category,
                   l.latitude, l.longitude, l.instructions_hint
            FROM campus.campus_landmarks l
            JOIN campus.campus_zones z ON z.id = l.zone_id
            WHERE l.campus_id = ? AND l.active = TRUE
            """;

    private final CampusRepository campusRepository;
    private final JdbcTemplate jdbcTemplate;
    private final GeofenceService geofenceService;
    private final DeliveryQuoteService deliveryQuoteService;

    private volatile CacheEntry<List<CampusResponse>> campusesCache;
    private final Map<UUID, CacheEntry<CampusMapDataResponse>> mapDataCache = new ConcurrentHashMap<>();
    private final Map<String, CacheEntry<List<LandmarkResponse>>> landmarksCache = new ConcurrentHashMap<>();

    public CampusService(
            CampusRepository campusRepository,
            JdbcTemplate jdbcTemplate,
            GeofenceService geofenceService,
            DeliveryQuoteService deliveryQuoteService
    ) {
        this.campusRepository = campusRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.geofenceService = geofenceService;
        this.deliveryQuoteService = deliveryQuoteService;
    }

    public List<CampusResponse> listActiveCampuses() {
        long now = System.currentTimeMillis();
        CacheEntry<List<CampusResponse>> cached = campusesCache;
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.value();
        }
        List<CampusResponse> fresh = campusRepository.findAllByActiveTrueOrderByNameAsc().stream()
                .map(CampusResponse::from)
                .toList();
        campusesCache = new CacheEntry<>(fresh, now + CACHE_TTL_MS);
        return fresh;
    }

    public CampusMapDataResponse getMapData(UUID campusId) {
        long now = System.currentTimeMillis();
        CacheEntry<CampusMapDataResponse> cached = mapDataCache.get(campusId);
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.value();
        }
        Campus campus = requireActiveCampus(campusId);
        List<CampusZoneResponse> zones = jdbcTemplate.query(
                """
                SELECT id, campus_id, code, name, base_fee_pesewas
                FROM campus.campus_zones
                WHERE campus_id = ? AND active = TRUE
                ORDER BY name
                """,
                (rs, rowNum) -> new CampusZoneResponse(
                        rs.getObject("id", UUID.class),
                        rs.getObject("campus_id", UUID.class),
                        rs.getString("name"),
                        rs.getString("code"),
                        rs.getLong("base_fee_pesewas")
                ),
                campusId
        );
        List<LandmarkResponse> landmarks = queryLandmarks(campusId, null);
        CampusMapDataResponse response = new CampusMapDataResponse(CampusResponse.from(campus), null, zones, landmarks);
        mapDataCache.put(campusId, new CacheEntry<>(response, now + CACHE_TTL_MS));
        return response;
    }

    public List<LandmarkResponse> getLandmarks(UUID campusId, String category) {
        String normalizedCategory = (category != null && !category.isBlank()) ? category.trim().toUpperCase() : null;
        String cacheKey = campusId + ":" + (normalizedCategory == null ? "ALL" : normalizedCategory);
        long now = System.currentTimeMillis();
        CacheEntry<List<LandmarkResponse>> cached = landmarksCache.get(cacheKey);
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.value();
        }
        requireActiveCampus(campusId);
        List<LandmarkResponse> fresh = queryLandmarks(campusId, normalizedCategory);
        landmarksCache.put(cacheKey, new CacheEntry<>(fresh, now + CACHE_TTL_MS));
        return fresh;
    }

    @Transactional
    public CampusResponse createCampus(CreateCampusRequest req) {
        String code = req.code().trim().toUpperCase();
        if (campusRepository.existsByCodeIgnoreCase(code)) {
            throw ApiException.conflict("CAMPUS_CODE_EXISTS", "A service area with this code already exists");
        }
        Campus campus = campusRepository.saveAndFlush(new Campus(
                code,
                req.name(),
                req.centerLat(),
                req.centerLng(),
                req.platformCutBps(),
                req.runnerCashCreditLimitPesewas()
        ));
        jdbcTemplate.update(
                """
                INSERT INTO campus.campus_zones (id, campus_id, code, name, base_fee_pesewas, active)
                VALUES (?, ?, 'CENTRAL', 'Central Area', 800, TRUE)
                ON CONFLICT (campus_id, code) DO NOTHING
                """,
                UUID.randomUUID(),
                campus.getId()
        );
        invalidateCaches();
        return CampusResponse.from(campus);
    }

    @Transactional
    public LandmarkResponse createLandmark(UUID campusId, CreateLandmarkRequest req) {
        requireActiveCampus(campusId);
        UUID zoneId = req.zoneId();
        if (zoneId == null) {
            List<UUID> defaultZones = jdbcTemplate.queryForList(
                    """
                    SELECT id FROM campus.campus_zones
                    WHERE campus_id = ? AND active = TRUE
                    ORDER BY CASE WHEN code = 'CENTRAL' THEN 0 ELSE 1 END, name
                    LIMIT 1
                    """,
                    UUID.class,
                    campusId
            );
            if (defaultZones.isEmpty()) {
                throw ApiException.badRequest("ZONE_REQUIRED", "No active zone exists for this service area");
            }
            zoneId = defaultZones.get(0);
        } else {
            Integer zoneCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM campus.campus_zones WHERE id = ? AND campus_id = ? AND active = TRUE",
                    Integer.class,
                    zoneId,
                    campusId
            );
            if (zoneCount == null || zoneCount != 1) {
                throw ApiException.badRequest("ZONE_NOT_FOUND", "Selected zone does not belong to this service area");
            }
        }

        String normalizedName = req.name().trim();
        Integer dupCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM campus.campus_landmarks WHERE campus_id = ? AND LOWER(name) = LOWER(?)",
                Integer.class,
                campusId,
                normalizedName
        );
        if (dupCount != null && dupCount > 0) {
            throw ApiException.conflict("LANDMARK_EXISTS", "A landmark with this name already exists in this service area");
        }

        UUID landmarkId = UUID.randomUUID();
        String normalizedCategory = req.category().trim().toUpperCase();
        String hint = req.instructionsHint() != null && !req.instructionsHint().isBlank()
                ? req.instructionsHint().trim()
                : null;
        jdbcTemplate.update(
                """
                INSERT INTO campus.campus_landmarks
                    (id, campus_id, zone_id, name, category, latitude, longitude, instructions_hint, active)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE)
                """,
                landmarkId,
                campusId,
                zoneId,
                normalizedName,
                normalizedCategory,
                BigDecimal.valueOf(req.lat()),
                BigDecimal.valueOf(req.lng()),
                hint
        );
        String zoneName = jdbcTemplate.queryForObject(
                "SELECT name FROM campus.campus_zones WHERE id = ?",
                String.class,
                zoneId
        );
        invalidateCaches();
        return new LandmarkResponse(
                landmarkId,
                campusId,
                zoneId,
                zoneName != null ? zoneName : "",
                normalizedName,
                normalizedCategory,
                req.lat(),
                req.lng(),
                hint
        );
    }

    public QuoteResponse quoteResponse(
            UUID campusId,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    ) {
        Campus campus = requireActiveCampus(campusId);
        return computeQuote(
                campus,
                pickupLandmarkId, dropoffLandmarkId,
                pickupLat, pickupLng,
                dropoffLat, dropoffLng,
                weightKg
        );
    }

    @Override
    public DeliveryQuote quote(UUID campusId, UUID pickupLandmarkId, UUID dropoffLandmarkId) {
        return quote(campusId, pickupLandmarkId, dropoffLandmarkId, null, null, null, null, 1.0);
    }

    @Override
    public DeliveryQuote quote(
            UUID campusId,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    ) {
        Campus campus = requireActiveCampus(campusId);
        QuoteResponse quote = computeQuote(
                campus,
                pickupLandmarkId, dropoffLandmarkId,
                pickupLat, pickupLng,
                dropoffLat, dropoffLng,
                weightKg
        );
        return new DeliveryQuote(
                quote.deliveryFeePesewas(),
                quote.runnerPayoutPesewas(),
                quote.platformCutPesewas(),
                campus.getPlatformCutBps(),
                quote.estimatedWalkMinutes(),
                quote.distanceMeters()
        );
    }

    @Override
    public void validateDeliveryLocations(
            UUID campusId,
            UUID pickupLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            UUID pickupZoneId,
            UUID dropoffLandmarkId,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            UUID dropoffZoneId
    ) {
        requireActiveCampus(campusId);
        geofenceService.validateLandmarkZone(campusId, pickupLandmarkId, pickupLat, pickupLng, pickupZoneId, "pickup");
        geofenceService.validateLandmarkZone(campusId, dropoffLandmarkId, dropoffLat, dropoffLng, dropoffZoneId, "drop-off");
    }

    public void invalidateCaches() {
        campusesCache = null;
        mapDataCache.clear();
        landmarksCache.clear();
    }

    private QuoteResponse computeQuote(
            Campus campus,
            UUID pickupLandmarkId,
            UUID dropoffLandmarkId,
            BigDecimal pickupLat,
            BigDecimal pickupLng,
            BigDecimal dropoffLat,
            BigDecimal dropoffLng,
            Double weightKg
    ) {
        return deliveryQuoteService.calculateQuote(
                campus,
                pickupLandmarkId,
                dropoffLandmarkId,
                pickupLat,
                pickupLng,
                dropoffLat,
                dropoffLng,
                weightKg
        );
    }

    private List<LandmarkResponse> queryLandmarks(UUID campusId, String category) {
        String sql = LANDMARK_SELECT + (category == null ? "" : " AND UPPER(l.category) = ?") + " ORDER BY l.name";
        if (category == null) {
            return jdbcTemplate.query(sql, CampusService::mapLandmark, campusId);
        }
        return jdbcTemplate.query(sql, CampusService::mapLandmark, campusId, category);
    }

    private Campus requireActiveCampus(UUID campusId) {
        return campusRepository.findByIdAndActiveTrue(campusId)
                .orElseThrow(() -> ApiException.notFound("CAMPUS_NOT_FOUND", "Active campus not found"));
    }

    private static LandmarkResponse mapLandmark(ResultSet rs, int rowNum) throws SQLException {
        return new LandmarkResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("campus_id", UUID.class),
                rs.getObject("zone_id", UUID.class),
                rs.getString("zone_name"),
                rs.getString("name"),
                rs.getString("category"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                rs.getString("instructions_hint")
        );
    }

    private record CacheEntry<T>(T value, long expiresAtMs) {
    }
}
