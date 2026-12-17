package com.digiyak.finance.internal;

import com.digiyak.finance.domain.LedgerAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccount, UUID> {

    Optional<LedgerAccount> findByOwnerUserIdAndAccountType(UUID ownerUserId, String accountType);

    Optional<LedgerAccount> findByOwnerUserIdIsNullAndAccountType(String accountType);

    List<LedgerAccount> findByOwnerUserIdOrderByCreatedAtAsc(UUID ownerUserId);
}
