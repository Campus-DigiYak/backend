package com.digiyak.finance.api;

import com.digiyak.finance.api.FinanceDtos.LedgerAuditSummaryResponse;
import com.digiyak.finance.api.FinanceDtos.LedgerEntryResponse;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Campus-scoped and global double-entry zero-sum ledger audit endpoints.
 */
@RestController
@Tag(name = "Ledger Audit", description = "Double-entry SUM(DEBIT) == SUM(CREDIT) reconciliation endpoints")
public class LedgerAuditController {

    private final JdbcTemplate jdbcTemplate;

    public LedgerAuditController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/api/v1/admin/ledger/audit")
    @PreAuthorize("hasAnyRole('CAMPUS_ADMIN', 'SUPER_ADMIN')")
    @Transactional(readOnly = true)
    @Operation(summary = "Audit double-entry balance for the admin's campus (or global for SUPER_ADMIN)")
    public LedgerAuditSummaryResponse campusAudit(@AuthenticationPrincipal AuthenticatedUser actor) {
        if (actor.isSuperAdmin()) {
            return buildAuditSummary(null);
        }
        if (actor.campusId() == null) {
            throw ApiException.forbidden("FORBIDDEN_CAMPUS_SCOPE", "Campus scope is required for ledger audit");
        }
        return buildAuditSummary(actor.campusId());
    }

    @GetMapping("/api/v1/super-admin/ledger/global")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Transactional(readOnly = true)
    @Operation(summary = "Audit global double-entry balance across all service areas")
    public LedgerAuditSummaryResponse globalAudit() {
        return buildAuditSummary(null);
    }

    private LedgerAuditSummaryResponse buildAuditSummary(UUID campusId) {
        String totalsSql = campusId == null
                ? """
                  SELECT
                    COALESCE(SUM(CASE WHEN e.entry_type = 'DEBIT' THEN e.amount_pesewas ELSE 0 END), 0)::BIGINT AS total_debits,
                    COALESCE(SUM(CASE WHEN e.entry_type = 'CREDIT' THEN e.amount_pesewas ELSE 0 END), 0)::BIGINT AS total_credits
                  FROM finance.ledger_entries e
                  """
                : """
                  SELECT
                    COALESCE(SUM(CASE WHEN e.entry_type = 'DEBIT' THEN e.amount_pesewas ELSE 0 END), 0)::BIGINT AS total_debits,
                    COALESCE(SUM(CASE WHEN e.entry_type = 'CREDIT' THEN e.amount_pesewas ELSE 0 END), 0)::BIGINT AS total_credits
                  FROM finance.ledger_entries e
                  JOIN finance.ledger_transactions t ON t.id = e.transaction_id
                  WHERE t.campus_id = ?
                  """;

        long[] totals = campusId == null
                ? jdbcTemplate.queryForObject(totalsSql, (rs, n) -> new long[]{
                        rs.getLong("total_debits"), rs.getLong("total_credits")
                })
                : jdbcTemplate.queryForObject(totalsSql, (rs, n) -> new long[]{
                        rs.getLong("total_debits"), rs.getLong("total_credits")
                }, campusId);

        long debits = totals != null ? totals[0] : 0L;
        long credits = totals != null ? totals[1] : 0L;

        String entriesSql = campusId == null
                ? """
                  SELECT e.id, e.transaction_id, e.entry_type, a.account_type, t.description,
                         e.amount_pesewas, COALESCE(t.external_reference, t.idempotency_key) AS ref, e.created_at
                  FROM finance.ledger_entries e
                  JOIN finance.ledger_transactions t ON t.id = e.transaction_id
                  JOIN finance.ledger_accounts a ON a.id = e.account_id
                  ORDER BY e.created_at DESC
                  LIMIT 50
                  """
                : """
                  SELECT e.id, e.transaction_id, e.entry_type, a.account_type, t.description,
                         e.amount_pesewas, COALESCE(t.external_reference, t.idempotency_key) AS ref, e.created_at
                  FROM finance.ledger_entries e
                  JOIN finance.ledger_transactions t ON t.id = e.transaction_id
                  JOIN finance.ledger_accounts a ON a.id = e.account_id
                  WHERE t.campus_id = ?
                  ORDER BY e.created_at DESC
                  LIMIT 50
                  """;

        List<LedgerEntryResponse> entries = campusId == null
                ? jdbcTemplate.query(entriesSql, LedgerAuditController::mapEntry)
                : jdbcTemplate.query(entriesSql, LedgerAuditController::mapEntry, campusId);

        return new LedgerAuditSummaryResponse(debits, credits, debits == credits, entries);
    }

    private static LedgerEntryResponse mapEntry(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        String type = rs.getString("entry_type");
        Timestamp ts = rs.getTimestamp("created_at");
        Instant createdAt = ts != null ? ts.toInstant() : Instant.now();
        return new LedgerEntryResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("transaction_id", UUID.class),
                type,
                type,
                rs.getString("account_type"),
                rs.getString("description"),
                rs.getLong("amount_pesewas"),
                rs.getString("ref"),
                createdAt
        );
    }
}
