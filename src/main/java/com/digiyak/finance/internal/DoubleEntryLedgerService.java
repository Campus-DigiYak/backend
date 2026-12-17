package com.digiyak.finance.internal;

import com.digiyak.finance.domain.LedgerAccount;
import com.digiyak.finance.domain.LedgerEntry;
import com.digiyak.finance.domain.LedgerTransaction;
import com.digiyak.shared.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class DoubleEntryLedgerService {

    public static final String PROVIDER_CLEARING = "PROVIDER_CLEARING";
    public static final String DELIVERY_ESCROW = "DELIVERY_ESCROW";
    public static final String PLATFORM_REVENUE = "PLATFORM_REVENUE";
    public static final String RUNNER_WALLET = "RUNNER_WALLET";
    public static final String RUNNER_CASH_FLOAT = "RUNNER_CASH_FLOAT";
    public static final String PAYOUT_CLEARING = "PAYOUT_CLEARING";

    private final LedgerAccountRepository accountRepository;
    private final LedgerTransactionRepository transactionRepository;
    private final LedgerEntryRepository entryRepository;

    public DoubleEntryLedgerService(
            LedgerAccountRepository accountRepository,
            LedgerTransactionRepository transactionRepository,
            LedgerEntryRepository entryRepository
    ) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.entryRepository = entryRepository;
    }

    public void recordCollection(
            String reference,
            UUID deliveryId,
            UUID campusId,
            long amountPesewas
    ) {
        LedgerAccount clearing = systemAccount(PROVIDER_CLEARING);
        LedgerAccount escrow = systemAccount(DELIVERY_ESCROW);
        post("payment:" + reference, reference, campusId, "Payment collected for delivery " + deliveryId,
                List.of(new Leg(clearing, LedgerEntry.EntryType.DEBIT, amountPesewas),
                        new Leg(escrow, LedgerEntry.EntryType.CREDIT, amountPesewas)));
    }

    public void settleCompletedDelivery(
            String idempotencyKey,
            UUID deliveryId,
            UUID campusId,
            UUID runnerUserId,
            long feePesewas,
            long runnerSharePesewas,
            long platformSharePesewas,
            boolean cashCollected
    ) {
        if (feePesewas <= 0 || runnerSharePesewas < 0 || platformSharePesewas < 0
                || Math.addExact(runnerSharePesewas, platformSharePesewas) != feePesewas) {
            throw ApiException.unprocessable("INVALID_LEDGER_SPLIT", "Delivery settlement must balance to its fee");
        }
        List<Leg> legs = new ArrayList<>();
        if (cashCollected) {
            legs.add(new Leg(userAccount(runnerUserId, campusId, RUNNER_CASH_FLOAT),
                    LedgerEntry.EntryType.DEBIT, platformSharePesewas));
            legs.add(new Leg(systemAccount(PLATFORM_REVENUE), LedgerEntry.EntryType.CREDIT, platformSharePesewas));
        } else {
            legs.add(new Leg(systemAccount(DELIVERY_ESCROW), LedgerEntry.EntryType.DEBIT, feePesewas));
            if (runnerSharePesewas > 0) {
                legs.add(new Leg(userAccount(runnerUserId, campusId, RUNNER_WALLET),
                        LedgerEntry.EntryType.CREDIT, runnerSharePesewas));
            }
            if (platformSharePesewas > 0) {
                legs.add(new Leg(systemAccount(PLATFORM_REVENUE),
                        LedgerEntry.EntryType.CREDIT, platformSharePesewas));
            }
        }
        post(idempotencyKey, deliveryId.toString(), campusId,
                "Completed delivery settlement " + deliveryId, legs);
    }

    public void recordPayout(String reference, UUID runnerId, UUID campusId, long amountPesewas) {
        LedgerAccount runnerWallet = userAccount(runnerId, campusId, RUNNER_WALLET);
        LedgerAccount payoutClearing = systemAccount(PAYOUT_CLEARING);
        post("payout:" + reference, reference, campusId, "Runner payout " + reference,
                List.of(new Leg(runnerWallet, LedgerEntry.EntryType.DEBIT, amountPesewas),
                        new Leg(payoutClearing, LedgerEntry.EntryType.CREDIT, amountPesewas)));
    }

    public void offsetRunnerCashFloat(String idempotencyKey, UUID runnerId, UUID campusId, long amountPesewas) {
        if (amountPesewas <= 0) {
            return;
        }
        post(idempotencyKey, null, campusId, "Offset runner physical-cash commission",
                List.of(new Leg(userAccount(runnerId, campusId, RUNNER_WALLET),
                                LedgerEntry.EntryType.DEBIT, amountPesewas),
                        new Leg(userAccount(runnerId, campusId, RUNNER_CASH_FLOAT),
                                LedgerEntry.EntryType.CREDIT, amountPesewas)));
    }

    @Transactional(readOnly = true)
    public long balance(UUID accountId) {
        long credit = 0;
        long debit = 0;
        for (LedgerEntry entry : entryRepository.findByAccountIdOrderByCreatedAtDesc(accountId)) {
            if (entry.getEntryType() == LedgerEntry.EntryType.CREDIT) {
                credit = Math.addExact(credit, entry.getAmountPesewas());
            } else {
                debit = Math.addExact(debit, entry.getAmountPesewas());
            }
        }
        return Math.subtractExact(credit, debit);
    }

    public LedgerAccount userAccount(UUID ownerUserId, UUID campusId, String accountType) {
        return accountRepository.findByOwnerUserIdAndAccountType(ownerUserId, accountType)
                .orElseGet(() -> accountRepository.save(new LedgerAccount(ownerUserId, campusId, accountType)));
    }

    public LedgerAccount systemAccount(String accountType) {
        return accountRepository.findByOwnerUserIdIsNullAndAccountType(accountType)
                .orElseGet(() -> accountRepository.save(new LedgerAccount(null, null, accountType)));
    }

    private void post(String idempotencyKey, String externalReference, UUID campusId, String description, List<Leg> legs) {
        if (transactionRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
            return;
        }
        long debitTotal = 0;
        long creditTotal = 0;
        for (Leg leg : legs) {
            if (leg.amountPesewas() <= 0) {
                throw ApiException.unprocessable("INVALID_LEDGER_AMOUNT", "Ledger entries must be positive");
            }
            if (leg.entryType() == LedgerEntry.EntryType.DEBIT) {
                debitTotal = Math.addExact(debitTotal, leg.amountPesewas());
            } else {
                creditTotal = Math.addExact(creditTotal, leg.amountPesewas());
            }
        }
        if (debitTotal != creditTotal) {
            throw ApiException.unprocessable("UNBALANCED_LEDGER_TRANSACTION",
                    "Debits and credits must be equal for every ledger transaction");
        }
        LedgerTransaction transaction = transactionRepository.save(
                new LedgerTransaction(idempotencyKey, externalReference, campusId, description));
        for (Leg leg : legs) {
            entryRepository.save(new LedgerEntry(
                    transaction.getId(), leg.account().getId(), leg.entryType(), leg.amountPesewas()));
        }
    }

    private record Leg(LedgerAccount account, LedgerEntry.EntryType entryType, long amountPesewas) {
    }
}
