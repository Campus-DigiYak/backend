package com.digiyak.finance.api;

import com.digiyak.finance.api.FinanceDtos.LedgerEntryResponse;
import com.digiyak.finance.api.FinanceDtos.PayoutRequestResponse;
import com.digiyak.finance.domain.LedgerAccount;
import com.digiyak.finance.domain.LedgerEntry;
import com.digiyak.finance.domain.LedgerTransaction;
import com.digiyak.finance.domain.Payout;
import com.digiyak.finance.internal.DoubleEntryLedgerService;
import com.digiyak.finance.internal.LedgerAccountRepository;
import com.digiyak.finance.internal.LedgerEntryRepository;
import com.digiyak.finance.internal.LedgerTransactionRepository;
import com.digiyak.finance.internal.PayoutDisbursementService;
import com.digiyak.finance.internal.PayoutRepository;
import com.digiyak.finance.internal.RunnerCashFloatService;
import com.digiyak.identity.IdentityModuleApi;
import com.digiyak.identity.IdentityModuleApi.UserPayoutContact;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * REST controller for user wallet balances, cash float, ledger entries, and runner payouts.
 */
@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallets", description = "Runner earnings, cash float, payouts, and ledger history")
public class WalletController {

    private final LedgerAccountRepository accountRepository;
    private final LedgerEntryRepository entryRepository;
    private final LedgerTransactionRepository transactionRepository;
    private final DoubleEntryLedgerService ledgerService;
    private final RunnerCashFloatService cashFloatService;
    private final PayoutRepository payoutRepository;
    private final PayoutDisbursementService payoutDisbursementService;
    private final IdentityModuleApi identityModuleApi;

    public WalletController(
            LedgerAccountRepository accountRepository,
            LedgerEntryRepository entryRepository,
            LedgerTransactionRepository transactionRepository,
            DoubleEntryLedgerService ledgerService,
            RunnerCashFloatService cashFloatService,
            PayoutRepository payoutRepository,
            PayoutDisbursementService payoutDisbursementService,
            IdentityModuleApi identityModuleApi
    ) {
        this.accountRepository = accountRepository;
        this.entryRepository = entryRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerService = ledgerService;
        this.cashFloatService = cashFloatService;
        this.payoutRepository = payoutRepository;
        this.payoutDisbursementService = payoutDisbursementService;
        this.identityModuleApi = identityModuleApi;
    }

    @GetMapping("/me")
    @Operation(summary = "Get authenticated user's wallet balance, cash float, and recent entries")
    public WalletSummaryResponse myWallet(@AuthenticationPrincipal AuthenticatedUser user) {
        List<LedgerAccount> accounts = accountRepository.findByOwnerUserIdOrderByCreatedAtAsc(user.userId());
        Map<UUID, String> accountTypes = accounts.stream()
                .collect(Collectors.toMap(LedgerAccount::getId, LedgerAccount::getAccountType, (a, b) -> a));

        long availableBalance = accounts.stream()
                .filter(acc -> DoubleEntryLedgerService.RUNNER_WALLET.equals(acc.getAccountType()))
                .findFirst()
                .map(acc -> ledgerService.balance(acc.getId()))
                .orElse(0L);

        long cashFloat = accounts.stream()
                .filter(acc -> DoubleEntryLedgerService.RUNNER_CASH_FLOAT.equals(acc.getAccountType()))
                .findFirst()
                .map(acc -> ledgerService.balance(acc.getId()))
                .orElse(0L);

        long cashCreditLimit = cashFloatService.creditLimitPesewas();
        boolean cashRunsSuspended = cashFloat < -cashCreditLimit;

        List<LedgerEntryResponse> recentEntries = List.of();
        if (!accountTypes.isEmpty()) {
            List<LedgerEntry> rawEntries = entryRepository.findByAccountIdInOrderByCreatedAtDesc(
                    accountTypes.keySet(), PageRequest.of(0, 20));
            List<UUID> txIds = rawEntries.stream().map(LedgerEntry::getTransactionId).distinct().toList();
            Map<UUID, LedgerTransaction> txMap = transactionRepository.findAllById(txIds).stream()
                    .collect(Collectors.toMap(LedgerTransaction::getId, Function.identity()));

            recentEntries = rawEntries.stream()
                    .map(entry -> {
                        LedgerTransaction tx = txMap.get(entry.getTransactionId());
                        String accountCode = accountTypes.getOrDefault(entry.getAccountId(), "WALLET");
                        String description = tx != null ? tx.getDescription() : accountCode;
                        String reference = tx != null && tx.getExternalReference() != null
                                ? tx.getExternalReference()
                                : (tx != null ? tx.getIdempotencyKey() : null);
                        return LedgerEntryResponse.from(entry, accountCode, description, reference);
                    })
                    .toList();
        }

        UserPayoutContact contact = identityModuleApi.getPayoutContact(user.userId());
        List<PayoutRequestResponse> payouts = payoutRepository
                .findByRunnerUserIdOrderByCreatedAtDesc(user.userId())
                .stream()
                .map(p -> PayoutRequestResponse.from(p, contact.momoProvider(), contact.momoNumber()))
                .toList();

        return new WalletSummaryResponse(
                availableBalance,
                0L,
                cashFloat,
                cashCreditLimit,
                cashRunsSuspended,
                recentEntries,
                payouts
        );
    }

    @PostMapping("/payouts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Request payout of available runner wallet balance (after cash-commission offset)")
    public PayoutRequestResponse requestPayout(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestHeader("Idempotency-Key") String idempotencyKey
    ) {
        Payout payout = payoutDisbursementService.request(user.userId(), user.campusId(), idempotencyKey);
        UserPayoutContact contact = identityModuleApi.getPayoutContact(user.userId());
        return PayoutRequestResponse.from(payout, contact.momoProvider(), contact.momoNumber());
    }

    public record WalletSummaryResponse(
            long availableBalancePesewas,
            long escrowPendingPesewas,
            long cashFloatPesewas,
            long cashCreditLimitPesewas,
            boolean cashRunsSuspended,
            List<LedgerEntryResponse> recentEntries,
            List<PayoutRequestResponse> payouts
    ) {
    }
}
