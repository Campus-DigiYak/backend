package com.digiyak.finance.internal;

import com.digiyak.finance.domain.LedgerEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    List<LedgerEntry> findByTransactionId(UUID transactionId);

    List<LedgerEntry> findByTransactionIdIn(List<UUID> transactionIds);

    List<LedgerEntry> findByAccountIdOrderByCreatedAtDesc(UUID accountId, Pageable pageable);

    List<LedgerEntry> findByAccountIdInOrderByCreatedAtDesc(Collection<UUID> accountIds, Pageable pageable);

    @Query(value = """
            SELECT COALESCE(SUM(CASE WHEN entry_type = 'CREDIT' THEN amount_pesewas ELSE -amount_pesewas END), 0)::BIGINT
            FROM finance.ledger_entries
            WHERE account_id = :accountId
            """, nativeQuery = true)
    long computeBalancePesewas(@Param("accountId") UUID accountId);
}
