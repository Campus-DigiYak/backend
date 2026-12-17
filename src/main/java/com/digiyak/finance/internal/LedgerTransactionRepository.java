package com.digiyak.finance.internal;

import com.digiyak.finance.domain.LedgerTransaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, UUID> {

    Optional<LedgerTransaction> findByIdempotencyKey(String idempotencyKey);

    List<LedgerTransaction> findByCampusIdOrderByCreatedAtDesc(UUID campusId, Pageable pageable);

    List<LedgerTransaction> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
