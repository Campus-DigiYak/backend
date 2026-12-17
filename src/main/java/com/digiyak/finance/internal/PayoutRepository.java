package com.digiyak.finance.internal;

import com.digiyak.finance.domain.Payout;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PayoutRepository extends JpaRepository<Payout, UUID> {

    Optional<Payout> findByIdempotencyKey(String idempotencyKey);

    List<Payout> findByRunnerUserIdOrderByCreatedAtDesc(UUID runnerUserId);
}
