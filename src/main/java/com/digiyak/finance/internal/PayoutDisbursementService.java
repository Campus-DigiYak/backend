package com.digiyak.finance.internal;

import com.digiyak.finance.domain.LedgerAccount;
import com.digiyak.finance.domain.Payout;
import com.digiyak.shared.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class PayoutDisbursementService {

    private final PayoutRepository payoutRepository;
    private final LedgerAccountRepository accountRepository;
    private final DoubleEntryLedgerService ledgerService;
    private final boolean mockMode;

    public PayoutDisbursementService(
            PayoutRepository payoutRepository,
            LedgerAccountRepository accountRepository,
            DoubleEntryLedgerService ledgerService,
            @Value("${digiyak.payment.provider:mock}") String provider
    ) {
        this.payoutRepository = payoutRepository;
        this.accountRepository = accountRepository;
        this.ledgerService = ledgerService;
        this.mockMode = "mock".equalsIgnoreCase(provider);
    }

    public Payout request(UUID runnerUserId, UUID campusId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_REQUIRED",
                    "A non-empty Idempotency-Key of at most 128 characters is required");
        }
        var existing = payoutRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            if (!existing.get().getRunnerUserId().equals(runnerUserId)) {
                throw ApiException.conflict("IDEMPOTENCY_KEY_CONFLICT",
                        "Idempotency-Key belongs to a different runner");
            }
            return existing.get();
        }
        if (!mockMode) {
            throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "PAYOUT_PROVIDER_UNAVAILABLE",
                    "Paystack transfers are not enabled; payout requests are available in mock mode only");
        }

        LedgerAccount wallet = ledgerService.userAccount(
                runnerUserId, campusId, DoubleEntryLedgerService.RUNNER_WALLET);
        LedgerAccount floatAccount = ledgerService.userAccount(
                runnerUserId, campusId, DoubleEntryLedgerService.RUNNER_CASH_FLOAT);
        long walletBalance = ledgerService.balance(wallet.getId());
        long floatBalance = ledgerService.balance(floatAccount.getId());
        long commissionOwed = Math.max(0, Math.negateExact(floatBalance));
        long offset = Math.min(Math.max(0, walletBalance), commissionOwed);
        long netAmount = Math.subtractExact(walletBalance, offset);
        if (netAmount <= 0) {
            throw ApiException.conflict("INSUFFICIENT_WALLET_BALANCE",
                    "No withdrawable runner balance remains after cash-commission offset");
        }

        String reference = "DYK-PAYOUT-" + UUID.randomUUID().toString().replace("-", "");
        Payout payout = payoutRepository.save(new Payout(runnerUserId, netAmount, reference, idempotencyKey, true));
        if (offset > 0) {
            ledgerService.offsetRunnerCashFloat("payout-offset:" + reference, runnerUserId, campusId, offset);
        }
        ledgerService.recordPayout(reference, runnerUserId, campusId, netAmount);
        return payout;
    }

    @Transactional(readOnly = true)
    public List<Payout> listForRunner(UUID runnerUserId) {
        return payoutRepository.findByRunnerUserIdOrderByCreatedAtDesc(runnerUserId);
    }
}
