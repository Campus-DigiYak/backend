package com.digiyak;

import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.internal.CampusService;
import com.digiyak.delivery.api.DeliveryDtos.CreateDeliveryRequest;
import com.digiyak.delivery.api.DeliveryDtos.DeliveryResponse;
import com.digiyak.delivery.domain.DeliveryEnums.DeliverySource;
import com.digiyak.delivery.domain.DeliveryEnums.DeliveryStatus;
import com.digiyak.delivery.domain.DeliveryEnums.PackageCategory;
import com.digiyak.delivery.domain.DeliveryEnums.PaymentMethod;
import com.digiyak.delivery.domain.DeliveryEnums.PaymentTiming;
import com.digiyak.delivery.domain.DeliveryRequest;
import com.digiyak.delivery.internal.DeliveryRequestRepository;
import com.digiyak.delivery.internal.DeliveryService;
import com.digiyak.dispatch.api.RunnerLocationController;
import com.digiyak.dispatch.api.RunnerLocationController.LocationHeartbeatRequest;
import com.digiyak.dispatch.domain.RunnerProfile;
import com.digiyak.dispatch.internal.AssignmentService;
import com.digiyak.dispatch.internal.RedisGeoRunnerService;
import com.digiyak.dispatch.internal.RedisGeoRunnerService.NearbyRunner;
import com.digiyak.dispatch.internal.RunnerProfileRepository;
import com.digiyak.dispatch.internal.TrailPersistenceService;
import com.digiyak.dispatch.internal.TrailPersistenceService.TrailPointView;
import com.digiyak.identity.domain.User;
import com.digiyak.identity.domain.UserRole;
import com.digiyak.identity.internal.UserRepository;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Live concurrency, Redis GEO proximity, and PostGIS trail persistence integration tests.
 */
@SpringBootTest
class RunnerClaimConcurrencyIT {

    @Autowired
    private CampusService campusService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DeliveryService deliveryService;

    @Autowired
    private DeliveryRequestRepository deliveryRequestRepository;

    @Autowired
    private AssignmentService assignmentService;

    @Autowired
    private RunnerLocationController runnerLocationController;

    @Autowired
    private RedisGeoRunnerService redisGeoRunnerService;

    @Autowired
    private RunnerProfileRepository runnerProfileRepository;

    @Autowired
    private TrailPersistenceService trailPersistenceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdDeliveryIds = new ArrayList<>();
    private UUID trackedCampusId;

    @AfterEach
    void cleanup() {
        for (UUID deliveryId : createdDeliveryIds) {
            jdbcTemplate.update("DELETE FROM dispatch.delivery_trail_points WHERE delivery_request_id = ?", deliveryId);
            jdbcTemplate.update("DELETE FROM delivery.delivery_requests WHERE id = ?", deliveryId);
            String pattern = "%" + deliveryId + "%";
            jdbcTemplate.update("DELETE FROM public.event_publication WHERE serialized_event LIKE ?", pattern);
            jdbcTemplate.update("DELETE FROM public.event_publication_archive WHERE serialized_event LIKE ?", pattern);
        }
        for (UUID userId : createdUserIds) {
            if (trackedCampusId != null) {
                redisGeoRunnerService.removeRunner(trackedCampusId, userId);
            }
            jdbcTemplate.update("DELETE FROM dispatch.runner_profile_transport_modes WHERE runner_user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM dispatch.runner_profiles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM identity.user_roles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM identity.users WHERE id = ?", userId);
        }
        createdDeliveryIds.clear();
        createdUserIds.clear();
    }

    @Test
    void verifiesSingleWinnerAcrossConcurrentVirtualThreads() throws Exception {
        CampusResponse campus = requireGhanaHub();
        trackedCampusId = campus.id();
        CampusMapDataResponse mapData = campusService.getMapData(campus.id());
        LandmarkResponse pickup = mapData.landmarks().get(0);
        LandmarkResponse dropoff = mapData.landmarks().get(1);

        User customer = createTestUser(campus.id(), "cust", false);
        int runnerCount = 8;
        List<User> runners = new ArrayList<>();
        for (int i = 0; i < runnerCount; i++) {
            runners.add(createTestUser(campus.id(), "runner" + i, true));
        }

        QuoteResponse quote = campusService.quoteResponse(
                campus.id(), pickup.id(), dropoff.id(), null, null, null, null, 1.0
        );
        AuthenticatedUser customerPrincipal = new AuthenticatedUser(
                customer.getId(), campus.id(), customer.getEmail(), Set.of("CUSTOMER")
        );
        DeliveryResponse delivery = deliveryService.createDelivery(
                customerPrincipal,
                new CreateDeliveryRequest(
                        campus.id(),
                        DeliverySource.STUDENT_P2P,
                        PackageCategory.DOCUMENTS_BOOKS,
                        "Concurrency test parcel",
                        pickup.id(),
                        pickup.zoneId(),
                        pickup.name(),
                        BigDecimal.valueOf(pickup.lat()),
                        BigDecimal.valueOf(pickup.lng()),
                        customer.getFullName(),
                        customer.getPhone(),
                        null,
                        dropoff.id(),
                        dropoff.zoneId(),
                        dropoff.name(),
                        BigDecimal.valueOf(dropoff.lat()),
                        BigDecimal.valueOf(dropoff.lng()),
                        "Recipient IT",
                        "0550001122",
                        null,
                        PaymentMethod.PHYSICAL_CASH,
                        PaymentTiming.PAY_ON_DELIVERY,
                        quote.deliveryFeePesewas(),
                        1.0
                ),
                "it-conc-" + UUID.randomUUID()
        );
        createdDeliveryIds.add(delivery.id());
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.FINDING_RUNNER);

        CountDownLatch ready = new CountDownLatch(runnerCount);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<UUID> winnerIds = new ArrayList<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Void>> futures = new ArrayList<>();
            for (User runner : runners) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    startGate.await(5, TimeUnit.SECONDS);
                    try {
                        assignmentService.claimAssignment(delivery.id(), runner.getId());
                        winners.incrementAndGet();
                        synchronized (winnerIds) {
                            winnerIds.add(runner.getId());
                        }
                    } catch (ObjectOptimisticLockingFailureException ex) {
                        conflicts.incrementAndGet();
                    } catch (ApiException ex) {
                        if (ex.getStatus() == HttpStatus.CONFLICT) {
                            conflicts.incrementAndGet();
                        } else {
                            throw ex;
                        }
                    }
                    return null;
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            startGate.countDown();
            for (Future<Void> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        }

        assertThat(winners.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(runnerCount - 1);

        DeliveryRequest saved = deliveryRequestRepository.findById(delivery.id()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(DeliveryStatus.RUNNER_ASSIGNED);
        assertThat(saved.getAssignedRunnerUserId()).isEqualTo(winnerIds.get(0));
        assertThat(saved.getVersion()).isGreaterThanOrEqualTo(1L);
    }

    @Test
    void syncsRunnerLocationToRedisGeoAndPersistsSampledPostgisTrailPoint() {
        CampusResponse campus = requireGhanaHub();
        trackedCampusId = campus.id();
        CampusMapDataResponse mapData = campusService.getMapData(campus.id());
        LandmarkResponse pickup = mapData.landmarks().get(0);
        LandmarkResponse dropoff = mapData.landmarks().get(1);

        User customer = createTestUser(campus.id(), "loc-cust", false);
        User runner = createTestUser(campus.id(), "loc-runner", true);

        QuoteResponse quote = campusService.quoteResponse(
                campus.id(), pickup.id(), dropoff.id(), null, null, null, null, 1.0
        );
        AuthenticatedUser customerPrincipal = new AuthenticatedUser(
                customer.getId(), campus.id(), customer.getEmail(), Set.of("CUSTOMER")
        );
        DeliveryResponse delivery = deliveryService.createDelivery(
                customerPrincipal,
                new CreateDeliveryRequest(
                        campus.id(),
                        DeliverySource.STUDENT_P2P,
                        PackageCategory.OTHER,
                        "Location tracking test parcel",
                        pickup.id(),
                        pickup.zoneId(),
                        pickup.name(),
                        BigDecimal.valueOf(pickup.lat()),
                        BigDecimal.valueOf(pickup.lng()),
                        customer.getFullName(),
                        customer.getPhone(),
                        null,
                        dropoff.id(),
                        dropoff.zoneId(),
                        dropoff.name(),
                        BigDecimal.valueOf(dropoff.lat()),
                        BigDecimal.valueOf(dropoff.lng()),
                        "Recipient Track",
                        "0550002233",
                        null,
                        PaymentMethod.PHYSICAL_CASH,
                        PaymentTiming.PAY_ON_DELIVERY,
                        quote.deliveryFeePesewas(),
                        1.0
                ),
                "it-loc-" + UUID.randomUUID()
        );
        createdDeliveryIds.add(delivery.id());

        assignmentService.claimAssignment(delivery.id(), runner.getId());

        BigDecimal lat = new BigDecimal("5.603712");
        BigDecimal lng = new BigDecimal("-0.187015");
        AuthenticatedUser runnerPrincipal = new AuthenticatedUser(
                runner.getId(), campus.id(), runner.getEmail(), Set.of("CUSTOMER", "RUNNER")
        );

        runnerLocationController.updateLocation(
                runnerPrincipal,
                new LocationHeartbeatRequest(lat, lng, delivery.id())
        );

        // Immediate second heartbeat inside the 3s sampling interval must not duplicate trail point
        runnerLocationController.updateLocation(
                runnerPrincipal,
                new LocationHeartbeatRequest(new BigDecimal("5.603800"), new BigDecimal("-0.187100"), delivery.id())
        );

        List<NearbyRunner> nearby = runnerLocationController.findNearby(campus.id(), lat, lng, 2.0, 20);
        assertThat(nearby)
                .anySatisfy(r -> {
                    assertThat(r.runnerUserId()).isEqualTo(runner.getId());
                    assertThat(r.distanceKm()).isLessThan(0.5);
                });

        RunnerProfile profile = runnerProfileRepository.findById(runner.getId()).orElseThrow();
        assertThat(profile.isOnline()).isTrue();
        assertThat(profile.getLatitude()).isEqualByComparingTo("5.603800");
        assertThat(profile.getLongitude()).isEqualByComparingTo("-0.187100");

        List<TrailPointView> trail = trailPersistenceService.findTrail(delivery.id(), 10);
        assertThat(trail).hasSize(1);
        assertThat(trail.get(0).runnerUserId()).isEqualTo(runner.getId());
        assertThat(trail.get(0).latitude()).isEqualByComparingTo(lat);
        assertThat(trail.get(0).longitude()).isEqualByComparingTo(lng);

        Integer srid = jdbcTemplate.queryForObject(
                "SELECT ST_SRID(location) FROM dispatch.delivery_trail_points WHERE delivery_request_id = ? LIMIT 1",
                Integer.class,
                delivery.id()
        );
        assertThat(srid).isEqualTo(4326);
    }

    private User createTestUser(UUID campusId, String tag, boolean runner) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String digits = String.format("%07d", Math.abs(suffix.hashCode()) % 10_000_000);
        User user = new User(
                campusId,
                "it-" + tag + "-" + suffix + "@digiyak.test",
                "024" + digits,
                "$2a$10$abcdefghijklmnopqrstuvABCDEFGH12345678901234567890123",
                "IT " + tag + " " + suffix,
                null
        );
        if (runner) {
            user.addRole(UserRole.RUNNER);
        }
        User saved = userRepository.save(user);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private CampusResponse requireGhanaHub() {
        return campusService.listActiveCampuses().stream()
                .filter(c -> "GH".equalsIgnoreCase(c.code()))
                .findFirst()
                .orElseGet(() -> campusService.listActiveCampuses().get(0));
    }
}
