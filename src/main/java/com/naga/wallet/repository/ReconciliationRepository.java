package com.naga.wallet.repository;

import java.util.ArrayList;
import java.util.List;

import com.naga.wallet.model.ReconciliationIssue;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReconciliationRepository {

    private static final String CREDIT_MINUS_DEBIT =
            "CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE -e.amount END";

    // The five checks. Each returns rows shaped: check_name, entity_id, expected, actual.
    private static final List<String> CHECKS = List.of(
            // 1. All debits = all credits
            "SELECT 'LEDGER_UNBALANCED', NULL::bigint, " +
                    "  COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0), " +
                    "  COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0) " +
                    "FROM ledger_entries " +
                    "HAVING COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0) " +
                    "    <> COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0)",

            // 2. Each transfer balances
            "SELECT 'TRANSFER_UNBALANCED', transfer_id, " +
                    "  COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0), " +
                    "  COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0) " +
                    "FROM ledger_entries GROUP BY transfer_id " +
                    "HAVING COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0) " +
                    "    <> COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0)",

            // 3. Stored balance = balance from entries
            "SELECT 'BALANCE_MISMATCH', a.id, " +
                    "  COALESCE(SUM(" + CREDIT_MINUS_DEBIT + "), 0), a.balance " +
                    "FROM accounts a LEFT JOIN ledger_entries e ON e.account_id = a.id " +
                    "GROUP BY a.id, a.balance " +
                    "HAVING a.balance <> COALESCE(SUM(" + CREDIT_MINUS_DEBIT + "), 0)",

            // 4. No user wallet below zero (computed from entries)
            "SELECT 'WALLET_OVERDRAWN', a.id, 0::bigint, SUM(" + CREDIT_MINUS_DEBIT + ") " +
                    "FROM accounts a JOIN ledger_entries e ON e.account_id = a.id " +
                    "WHERE a.kind = 'USER_WALLET' GROUP BY a.id " +
                    "HAVING SUM(" + CREDIT_MINUS_DEBIT + ") < 0",

            // 5. Every money-moving transfer has entries
            "SELECT 'TRANSFER_WITHOUT_ENTRIES', t.id, NULL::bigint, NULL::bigint " +
                    "FROM transfers t " +
                    "WHERE t.status NOT IN ('HELD', 'REJECTED') " +
                    "  AND NOT EXISTS (SELECT 1 FROM ledger_entries e WHERE e.transfer_id = t.id)"
    );

    private final JdbcTemplate jdbcTemplate;

    public ReconciliationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Take the "counting in progress" lock. If another run holds it, this fails immediately (NOWAIT).
    public void lockJob(String jobName) {
        jdbcTemplate.queryForObject(
                "SELECT id FROM job_locks WHERE job_name = ? FOR UPDATE NOWAIT",
                Long.class, jobName);
    }

    public long insertRun() {
        return jdbcTemplate.queryForObject(
                "INSERT INTO reconciliation_runs (status) VALUES ('RUNNING') RETURNING id",
                Long.class);
    }

    public List<ReconciliationIssue> runAllChecks() {
        List<ReconciliationIssue> issues = new ArrayList<>();
        for (String sql : CHECKS) {
            issues.addAll(jdbcTemplate.query(sql, (rs, rowNum) -> new ReconciliationIssue(
                    rs.getString(1),
                    longOrNull(rs, 2),
                    longOrNull(rs, 3),
                    longOrNull(rs, 4))));
        }
        return issues;
    }

    // getLong() returns 0 for NULL, so check wasNull() to keep a real NULL as null
    private static Long longOrNull(java.sql.ResultSet rs, int column) throws java.sql.SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    public void insertIssue(long runId, ReconciliationIssue issue) {
        jdbcTemplate.update(
                "INSERT INTO reconciliation_issues (run_id, check_name, entity_id, expected, actual) " +
                        "VALUES (?, ?, ?, ?, ?)",
                runId, issue.checkName(), issue.entityId(), issue.expected(), issue.actual());
    }

    public void finishRun(long runId, String status, int issueCount) {
        jdbcTemplate.update(
                "UPDATE reconciliation_runs SET finished_at = clock_timestamp(), status = ?, issue_count = ? WHERE id = ?",
                status, issueCount, runId);
    }
}