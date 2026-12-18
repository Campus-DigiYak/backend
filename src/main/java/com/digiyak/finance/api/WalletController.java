package com.digiyak.finance.api;

import com.digiyak.finance.api.FinanceDtos.LedgerEntryResponse;
import com.digiyak.finance.api.FinanceDtos.PayoutRequestResponse;
import com.digiyak.finance.domain.LedgerAccount;
import com.digiyak.finance.internal.DoubleEntryLedgerService;
import com.digiyak.finance.internal.LedgerAccountRepository;
import com.digiyak.finance.internal.LedgerEntryRepository;
import com.digiyak.finance.internal.PayoutRepository;
import com.digiyak.finance.internal.RunnerCashFloatService;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller for user wallet balances, cash float, ledger entries, and payouts.
 */
@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallets", description = "Runner earnings, cash float, and ledger history")
public class WalletController {

    private final LedgerAccountRepository accountRepository;
    private final LedgerEntryRepository entryRepository;
    private final DoubleEntryLedgerService ledgerService;
    private final RunnerCashFloatService cashFloatService;
    private final PayoutRepository payoutRepository;

    public WalletController(
            LedgerAccountRepository accountRepository,
            LedgerEntryRepository entryRepository,
            DoubleEntryLedgerService ledgerService,
            RunnerCashFloatService cashFloatService,
            PayoutRepository payoutRepository
    ) {
        this.accountRepository = accountRepository;
        this.entryRepository = entryRepository;
        this.ledgerService = ledgerService;
        this.cashFloatService = cashFloatService;
        this.payoutRepository = payoutRepository;
    }

    @GetMapping("/me")
    @Operation(summary = "Get authenticated user's wallet balance, cash float, and recent entries")
    public WalletSummaryResponse myWallet(@AuthenticationPrincipal AuthenticatedUser user) {
        long availableBalance = accountRepository
                .findByOwnerUserIdAndAccountType(user.userId(), DoubleEntryLedgerService.RUNNER_WALLET)
                .map(acc -> ledgerService.balance(acc.getId()))
                .orElse(0L);

        long escrowPending = 0L;

        long cashFloat = cashFloatService.balancePesewas(user.userId());
        long cashCreditLimit = cashFloatService.creditLimitPesewas();
        boolean cashRunsSuspended = cashFloat < -cashCreditLimit;

        List<LedgerEntryResponse> recentEntries = accountRepository
                .findByOwnerUserIdOrderByCreatedAtAsc(user.userId())
                .stream()
                .map(LedgerAccount::getId)
                .flatMap(accId -> entryRepository.findByAccountIdOrderByCreatedAtDesc(accId, PageRequest.of(0, 15)).stream())
                .map(LedgerEntryResponse::from)
                .limit(20)
                .toList();

        List<PayoutRequestResponse> payouts = payoutRepository
                .findByRunnerUserIdOrderByCreatedAtDesc(user.userId())
                .stream()
                .map(PayoutRequestResponse::from)
                .toList();

        return new WalletSummaryResponse(
                availableBalance,
                escrowPending,
                cashFloat,
                cashCreditLimit,
                cashRunsSuspended,
                recentEntries,
                payouts
        );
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
