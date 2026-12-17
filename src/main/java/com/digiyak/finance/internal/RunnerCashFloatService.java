package com.digiyak.finance.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class RunnerCashFloatService {

    private final LedgerAccountRepository accountRepository;
    private final DoubleEntryLedgerService ledgerService;
    private final long creditLimitPesewas;

    public RunnerCashFloatService(
            LedgerAccountRepository accountRepository,
            DoubleEntryLedgerService ledgerService,
            @Value("${digiyak.economics.default-runner-cash-credit-limit-pesewas:1000}") long creditLimitPesewas
    ) {
        this.accountRepository = accountRepository;
        this.ledgerService = ledgerService;
        this.creditLimitPesewas = creditLimitPesewas;
    }

    public long balancePesewas(UUID runnerUserId) {
        return accountRepository.findByOwnerUserIdAndAccountType(
                        runnerUserId, DoubleEntryLedgerService.RUNNER_CASH_FLOAT)
                .map(account -> ledgerService.balance(account.getId()))
                .orElse(0L);
    }

    public long creditLimitPesewas() {
        return creditLimitPesewas;
    }
}
