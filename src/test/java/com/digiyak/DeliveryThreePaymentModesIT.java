package com.digiyak;

import com.digiyak.campus.api.CampusDtos.CampusMapDataResponse;
import com.digiyak.campus.api.CampusDtos.CampusResponse;
import com.digiyak.campus.api.CampusDtos.LandmarkResponse;
import com.digiyak.campus.api.CampusDtos.QuoteResponse;
import com.digiyak.campus.internal.CampusService;
import com.digiyak.delivery.api.DeliveryDtos.CreateDeliveryRequest;
import com.digiyak.delivery.api.DeliveryDtos.DeliveryResponse;
import com.digiyak.delivery.domain.DeliveryEnums.CashCollectionStatus;
import com.digiyak.delivery.domain.DeliveryEnums.DeliverySource;
import com.digiyak.delivery.domain.DeliveryEnums.DeliveryStatus;
import com.digiyak.delivery.domain.DeliveryEnums.PackageCategory;
import com.digiyak.delivery.domain.DeliveryEnums.PaymentMethod;
import com.digiyak.delivery.domain.DeliveryEnums.PaymentTiming;
import com.digiyak.delivery.domain.DeliveryRequest;
import com.digiyak.delivery.internal.DeliveryRequestRepository;
import com.digiyak.delivery.internal.DeliveryService;
import com.digiyak.dispatch.internal.AssignmentService;
import com.digiyak.finance.domain.LedgerAccount;
import com.digiyak.finance.domain.PaymentIntent;
import com.digiyak.finance.domain.Payout;
import com.digiyak.finance.internal.DoubleEntryLedgerService;
import com.digiyak.finance.internal.LedgerAccountRepository;
import com.digiyak.finance.internal.LedgerTransactionRepository;
import com.digiyak.finance.internal.PaymentIntentService;
import com.digiyak.finance.internal.PayoutDisbursementService;
import com.digiyak.finance.internal.RunnerCashFloatService;
import com.digiyak.identity.domain.User;
import com.digiyak.identity.domain.UserRole;
import com.digiyak.identity.internal.UserRepository;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * End-to-end integration test exercising all three payment modes ({@code MOMO_PREPAID},
 * {@code MOMO_PAY_AFTER_DELIVERY}, {@code PHYSICAL_CASH}), async Spring Modulith settlement,
 * runner cash-float auto-offset on payout, and double-entry zero-sum ledger invariant.
 */
@SpringBootTest(properties = "digiyak.payment.provider=mock")
class DeliveryThreePaymentModesIT {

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
    private PaymentIntentService paymentIntentService;

    @Autowired
    private DoubleEntryLedgerService ledgerService;

    @Autowired
    private LedgerAccountRepository ledgerAccountRepository;

    @Autowired
    private LedgerTransactionRepository ledgerTransactionRepository;

    @Autowired
    private RunnerCashFloatService runnerCashFloatService;

    @Autowired
    private PayoutDisbursementService payoutDisbursementService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<UUID> createdUserIds = new ArrayList<>();
    private final List<UUID> createdDeliveryIds = new ArrayList<>();
    private final List<String> createdPaymentRefs = new ArrayList<>();
    private final List<String> createdPayoutRefs = new ArrayList<>();

    @AfterEach
    void cleanup() {
        List<String> txKeys = new ArrayList<>();
        for (UUID deliveryId : createdDeliveryIds) {
            txKeys.add("delivery-settlement:" + deliveryId);
        }
        for (String ref : createdPaymentRefs) {
            txKeys.add("payment:" + ref);
        }
        for (String ref : createdPayoutRefs) {
            txKeys.add("payout:" + ref);
            txKeys.add("payout-offset:" + ref);
        }
        for (String key : txKeys) {
            jdbcTemplate.update(
                    "DELETE FROM finance.ledger_entries WHERE transaction_id IN "
                            + "(SELECT id FROM finance.ledger_transactions WHERE idempotency_key = ?)",
                    key
            );
            jdbcTemplate.update("DELETE FROM finance.ledger_transactions WHERE idempotency_key = ?", key);
        }
        for (UUID deliveryId : createdDeliveryIds) {
            jdbcTemplate.update("DELETE FROM finance.payment_intents WHERE delivery_request_id = ?", deliveryId);
            jdbcTemplate.update("DELETE FROM delivery.delivery_requests WHERE id = ?", deliveryId);
            String pattern = "%" + deliveryId + "%";
            jdbcTemplate.update("DELETE FROM public.event_publication WHERE serialized_event LIKE ?", pattern);
            jdbcTemplate.update("DELETE FROM public.event_publication_archive WHERE serialized_event LIKE ?", pattern);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM finance.payouts WHERE runner_user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM finance.ledger_accounts WHERE owner_user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM identity.user_roles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM identity.users WHERE id = ?", userId);
        }
        createdPaymentRefs.clear();
        createdPayoutRefs.clear();
        createdDeliveryIds.clear();
        createdUserIds.clear();
    }

    @Test
    void verifiesPrepaidPayAfterAndCashFloatAutoOffset() throws InterruptedException {
        CampusResponse campus = requireGhanaHub();
        CampusMapDataResponse mapData = campusService.getMapData(campus.id());
        LandmarkResponse pickup = mapData.landmarks().get(0);
        LandmarkResponse dropoff = mapData.landmarks().get(1);
        QuoteResponse quote = campusService.quoteResponse(
                campus.id(), pickup.id(), dropoff.id(), null, null, null, null, 1.0
        );

        long[] beforeTotals = ledgerTotals();

        User customer = createTestUser(campus.id(), "pay-cust", false);
        User runner = createTestUser(campus.id(), "pay-runner", true);
        AuthenticatedUser customerPrincipal = new AuthenticatedUser(
                customer.getId(), campus.id(), customer.getEmail(), Set.of("CUSTOMER")
        );

        // 1. MOMO_PREPAID
        DeliveryResponse prepaid = createDelivery(customerPrincipal, campus.id(), pickup, dropoff,
                quote.deliveryFeePesewas(), PaymentMethod.MOMO_PREPAID, PaymentTiming.PREPAID);
        assertThat(prepaid.status()).isEqualTo(DeliveryStatus.AWAITING_PAYMENT);

        PaymentIntent prepaidIntent = paymentIntentService.initialize(
                customerPrincipal, prepaid.id(), "it-pi-pre-" + UUID.randomUUID()
        );
        createdPaymentRefs.add(prepaidIntent.getReference());
        paymentIntentService.approveMock(customerPrincipal, prepaidIntent.getReference());
        assertThat(deliveryRequestRepository.findById(prepaid.id()).orElseThrow().getStatus())
                .isEqualTo(DeliveryStatus.FINDING_RUNNER);

        assignmentService.claimAssignment(prepaid.id(), runner.getId());
        assignmentService.pickupAssignment(prepaid.id(), runner.getId(), prepaid.pickupCode(), null);
        assignmentService.completeAssignment(prepaid.id(), runner.getId(), prepaid.deliveryPin(), false, null);
        awaitSettlement("delivery-settlement:" + prepaid.id());

        LedgerAccount walletAccount = ledgerAccountRepository
                .findByOwnerUserIdAndAccountType(runner.getId(), DoubleEntryLedgerService.RUNNER_WALLET)
                .orElseThrow();
        assertThat(ledgerService.balance(walletAccount.getId())).isEqualTo(quote.runnerPayoutPesewas());

        // 2. MOMO_PAY_AFTER_DELIVERY
        DeliveryResponse payAfter = createDelivery(customerPrincipal, campus.id(), pickup, dropoff,
                quote.deliveryFeePesewas(), PaymentMethod.MOMO_PAY_AFTER_DELIVERY, PaymentTiming.PAY_ON_DELIVERY);
        assertThat(payAfter.status()).isEqualTo(DeliveryStatus.FINDING_RUNNER);

        assignmentService.claimAssignment(payAfter.id(), runner.getId());
        assignmentService.pickupAssignment(payAfter.id(), runner.getId(), payAfter.pickupCode(), null);
        assignmentService.requestHandoffPayment(payAfter.id(), runner.getId());
        assertThat(deliveryRequestRepository.findById(payAfter.id()).orElseThrow().getStatus())
                .isEqualTo(DeliveryStatus.AWAITING_HANDOFF_PAYMENT);

        PaymentIntent handoffIntent = paymentIntentService.initialize(
                customerPrincipal, payAfter.id(), "it-pi-post-" + UUID.randomUUID()
        );
        createdPaymentRefs.add(handoffIntent.getReference());
        paymentIntentService.approveMock(customerPrincipal, handoffIntent.getReference());
        assertThat(deliveryRequestRepository.findById(payAfter.id()).orElseThrow().getStatus())
                .isEqualTo(DeliveryStatus.DELIVERED);
        awaitSettlement("delivery-settlement:" + payAfter.id());

        assertThat(ledgerService.balance(walletAccount.getId())).isEqualTo(quote.runnerPayoutPesewas() * 2);

        // 3. PHYSICAL_CASH + cash-commission float auto-offset on payout
        DeliveryResponse cash = createDelivery(customerPrincipal, campus.id(), pickup, dropoff,
                quote.deliveryFeePesewas(), PaymentMethod.PHYSICAL_CASH, PaymentTiming.PAY_ON_DELIVERY);
        assertThat(cash.status()).isEqualTo(DeliveryStatus.FINDING_RUNNER);
        assertThat(cash.cashCollectionStatus()).isEqualTo(CashCollectionStatus.PENDING_COLLECTION);

        assignmentService.claimAssignment(cash.id(), runner.getId());
        assignmentService.pickupAssignment(cash.id(), runner.getId(), cash.pickupCode(), null);
        assertThatThrownBy(() -> assignmentService.completeAssignment(
                cash.id(), runner.getId(), cash.deliveryPin(), false, null
        ))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("CASH_CONFIRMATION_REQUIRED");

        assignmentService.completeAssignment(cash.id(), runner.getId(), cash.deliveryPin(), true, null);
        DeliveryRequest completedCash = deliveryRequestRepository.findById(cash.id()).orElseThrow();
        assertThat(completedCash.getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(completedCash.getCashCollectionStatus()).isEqualTo(CashCollectionStatus.COLLECTED_BY_RUNNER);
        awaitSettlement("delivery-settlement:" + cash.id());

        assertThat(runnerCashFloatService.balancePesewas(runner.getId()))
                .isEqualTo(-quote.platformCutPesewas());

        Payout payout = payoutDisbursementService.request(
                runner.getId(), campus.id(), "it-payout-" + UUID.randomUUID()
        );
        createdPayoutRefs.add(payout.getReference());

        long expectedNetPayout = (quote.runnerPayoutPesewas() * 2) - quote.platformCutPesewas();
        assertThat(payout.getStatus()).isEqualTo(Payout.Status.PAID);
        assertThat(payout.getAmountPesewas()).isEqualTo(expectedNetPayout);
        assertThat(ledgerService.balance(walletAccount.getId())).isZero();
        assertThat(runnerCashFloatService.balancePesewas(runner.getId())).isZero();

        // Double-entry zero-sum invariant across the ledger
        long[] afterTotals = ledgerTotals();
        assertThat(afterTotals[0]).isGreaterThan(beforeTotals[0]);
        assertThat(afterTotals[0]).isEqualTo(afterTotals[1]);
    }

    private DeliveryResponse createDelivery(
            AuthenticatedUser customer,
            UUID campusId,
            LandmarkResponse pickup,
            LandmarkResponse dropoff,
            long feePesewas,
            PaymentMethod method,
            PaymentTiming timing
    ) {
        DeliveryResponse response = deliveryService.createDelivery(
                customer,
                new CreateDeliveryRequest(
                        campusId,
                        DeliverySource.STUDENT_P2P,
                        PackageCategory.PREPAID_FOOD,
                        "Payment IT (" + method + ")",
                        pickup.id(),
                        pickup.zoneId(),
                        pickup.name(),
                        BigDecimal.valueOf(pickup.lat()),
                        BigDecimal.valueOf(pickup.lng()),
                        "Sender IT",
                        "0240001111",
                        null,
                        dropoff.id(),
                        dropoff.zoneId(),
                        dropoff.name(),
                        BigDecimal.valueOf(dropoff.lat()),
                        BigDecimal.valueOf(dropoff.lng()),
                        "Recipient IT",
                        "0550003344",
                        null,
                        method,
                        timing,
                        feePesewas,
                        1.0
                ),
                "it-pay-" + UUID.randomUUID()
        );
        createdDeliveryIds.add(response.id());
        return response;
    }

    private void awaitSettlement(String idempotencyKey) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(deadline)) {
            if (ledgerTransactionRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
                return;
            }
            Thread.sleep(100L);
        }
        throw new AssertionError("Timed out waiting for async ledger settlement: " + idempotencyKey);
    }

    private long[] ledgerTotals() {
        long[] totals = jdbcTemplate.queryForObject(
                """
                SELECT
                  COALESCE(SUM(CASE WHEN entry_type = 'DEBIT' THEN amount_pesewas ELSE 0 END), 0)::BIGINT AS total_debits,
                  COALESCE(SUM(CASE WHEN entry_type = 'CREDIT' THEN amount_pesewas ELSE 0 END), 0)::BIGINT AS total_credits
                FROM finance.ledger_entries
                """,
                (rs, rowNum) -> new long[]{rs.getLong("total_debits"), rs.getLong("total_credits")}
        );
        return totals != null ? totals : new long[]{0L, 0L};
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
