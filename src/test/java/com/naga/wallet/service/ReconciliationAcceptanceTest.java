package com.naga.wallet.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.naga.wallet.TestcontainersConfiguration;
import com.naga.wallet.dto.ReconciliationResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReconciliationAcceptanceTest {

    // Account ids from the test seed (V1000__test_accounts.sql)
    static final long CASH_IN = 1, ASHA_MAIN = 4, ASHA_SAVINGS = 5, RAHUL_MAIN = 6;

    @Autowired ReconciliationService reconciliationService;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void seedTenThousandCorrectTransfers() {
        wipe();

        // 10,000 transfers: half top-ups (₹10 cash-in → Asha), half payments (₹5 Asha → Rahul)
        jdbc.update(
                "INSERT INTO transfers (type, status, amount) " +
                        "SELECT CASE WHEN g % 2 = 1 THEN 'TOP_UP' ELSE 'PEER_TRANSFER' END, 'COMPLETED', " +
                        "       CASE WHEN g % 2 = 1 THEN 1000 ELSE 500 END " +
                        "FROM generate_series(1, 10000) AS g");

        // Both ledger lines for every transfer
        jdbc.update(
                "INSERT INTO ledger_entries (transfer_id, account_id, direction, amount) " +
                        "SELECT id, CASE WHEN type = 'TOP_UP' THEN ? ELSE ? END, 'DEBIT', amount FROM transfers",
                CASH_IN, ASHA_MAIN);
        jdbc.update(
                "INSERT INTO ledger_entries (transfer_id, account_id, direction, amount) " +
                        "SELECT id, CASE WHEN type = 'TOP_UP' THEN ? ELSE ? END, 'CREDIT', amount FROM transfers",
                ASHA_MAIN, RAHUL_MAIN);

        // Stored balances computed from the ledger, so everything agrees
        jdbc.update(
                "UPDATE accounts a SET balance = COALESCE((" +
                        "  SELECT SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE -e.amount END) " +
                        "  FROM ledger_entries e WHERE e.account_id = a.id), 0)");
    }

    @AfterEach
    void cleanUp() {
        wipe();   // leave the shared test database clean for the other test classes
    }

    @Test
    void cleanLedger_passes() {
        ReconciliationResult result = reconciliationService.run();

        assertEquals("PASSED", result.status());
        assertEquals(0, result.issueCount());
    }

    @Test
    void reportsTheThreeCorruptions_andNothingElse() {
        long topUp = jdbc.queryForObject("SELECT MIN(id) FROM transfers WHERE type = 'TOP_UP'", Long.class);
        long payment = jdbc.queryForObject("SELECT MIN(id) FROM transfers WHERE type = 'PEER_TRANSFER'", Long.class);

        jdbc.execute("ALTER TABLE ledger_entries DISABLE TRIGGER trg_ledger_entries_append_only");
        try {
            // A. Change one entry's amount
            jdbc.update("UPDATE ledger_entries SET amount = amount + 1 " +
                    "WHERE transfer_id = ? AND direction = 'CREDIT'", topUp);
            // B. Delete one credit
            jdbc.update("DELETE FROM ledger_entries WHERE transfer_id = ? AND direction = 'CREDIT'", payment);
        } finally {
            jdbc.execute("ALTER TABLE ledger_entries ENABLE TRIGGER trg_ledger_entries_append_only");
        }
        // C. Change one stored balance
        jdbc.update("UPDATE accounts SET balance = 12345 WHERE id = ?", ASHA_SAVINGS);

        ReconciliationResult result = reconciliationService.run();

        List<String> found = jdbc.queryForList(
                "SELECT check_name || ':' || COALESCE(entity_id::text, '-') " +
                        "FROM reconciliation_issues WHERE run_id = ?",
                String.class, result.runId());

        assertEquals("FAILED", result.status());
        assertEquals(6, found.size());
        assertEquals(Set.of(
                "LEDGER_UNBALANCED:-",                  // A + B: totals no longer match
                "TRANSFER_UNBALANCED:" + topUp,         // A
                "BALANCE_MISMATCH:" + ASHA_MAIN,        // A
                "TRANSFER_UNBALANCED:" + payment,       // B
                "BALANCE_MISMATCH:" + RAHUL_MAIN,       // B
                "BALANCE_MISMATCH:" + ASHA_SAVINGS      // C
        ), new HashSet<>(found));
    }

    private void wipe() {
        jdbc.execute("TRUNCATE ledger_entries, transfers, idempotency_keys, " +
                "reconciliation_issues, reconciliation_runs RESTART IDENTITY CASCADE");
        jdbc.update("UPDATE accounts SET balance = 0");
    }
}