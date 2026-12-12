package com.naga.wallet.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.naga.wallet.TestcontainersConfiguration;
import com.naga.wallet.dto.TransferResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RiskRulesTest {

    static final long CASH_IN = 1, ASHA = 4, RAHUL = 6;

    @Autowired TransferService transferService;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void cleanStart() {
        jdbc.execute("TRUNCATE ledger_entries, transfers, idempotency_keys, " +
                "reconciliation_issues, reconciliation_runs RESTART IDENTITY CASCADE");
        jdbc.update("UPDATE accounts SET balance = 0");
    }

    @Test
    void largeTransfer_isHeld_andMovesNoMoney() {
        topUp(ASHA, 10_000_000);                                     // ₹1,00,000

        TransferResult result = transferService.transfer(ASHA, RAHUL, 5_000_000);   // ₹50,000

        assertEquals("HELD", result.status());
        assertEquals(10_000_000L, balance(ASHA));                    // unchanged
        assertEquals(0L, balance(RAHUL));                            // unchanged
        assertEquals(0L, entriesFor(result.transferId()));           // no ledger lines
        assertEquals(List.of("LARGE_AMOUNT:HOLD"), flagsFor(result.transferId()));
    }

    @Test
    void goingOverTheDailyLimit_isHeld() {
        topUp(ASHA, 20_000_000);                                     // ₹2,00,000

        assertEquals("COMPLETED", transferService.transfer(ASHA, RAHUL, 4_000_000).status());  // ₹40,000
        assertEquals("COMPLETED", transferService.transfer(ASHA, RAHUL, 4_000_000).status());  // ₹80,000 today
        TransferResult third = transferService.transfer(ASHA, RAHUL, 4_000_000);              // would be ₹1,20,000

        assertEquals("HELD", third.status());
        assertEquals(List.of("DAILY_LIMIT:HOLD"), flagsFor(third.transferId()));
    }

    @Test
    void sixthTransferInTenMinutes_isFlagged_butStillCompletes() {
        topUp(ASHA, 100_000);                                        // ₹1,000

        for (int i = 0; i < 5; i++) {
            transferService.transfer(ASHA, RAHUL, 1_000);            // 5 small transfers: no flags
        }
        TransferResult sixth = transferService.transfer(ASHA, RAHUL, 1_000);

        assertEquals("COMPLETED", sixth.status());                   // FLAG lets money move
        assertEquals(1L, entriesFor(sixth.transferId()) / 2);        // its 2 ledger lines exist
        assertEquals(List.of("VELOCITY:FLAG"), flagsFor(sixth.transferId()));
    }

    // Fund a wallet the proper way: a TOP_UP transfer through the ledger
    private void topUp(long accountId, long amount) {
        long transferId = jdbc.queryForObject(
                "INSERT INTO transfers (type, status, amount, from_account_id, to_account_id) " +
                        "VALUES ('TOP_UP', 'COMPLETED', ?, ?, ?) RETURNING id",
                Long.class, amount, CASH_IN, accountId);
        jdbc.update("INSERT INTO ledger_entries (transfer_id, account_id, direction, amount) VALUES (?, ?, 'DEBIT', ?)",
                transferId, CASH_IN, amount);
        jdbc.update("INSERT INTO ledger_entries (transfer_id, account_id, direction, amount) VALUES (?, ?, 'CREDIT', ?)",
                transferId, accountId, amount);
        jdbc.update("UPDATE accounts SET balance = balance - ? WHERE id = ?", amount, CASH_IN);
        jdbc.update("UPDATE accounts SET balance = balance + ? WHERE id = ?", amount, accountId);
    }

    private long balance(long accountId) {
        return jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?", Long.class, accountId);
    }

    private long entriesFor(long transferId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries WHERE transfer_id = ?", Long.class, transferId);
    }

    private List<String> flagsFor(long transferId) {
        return jdbc.queryForList(
                "SELECT rule_code || ':' || action FROM risk_flags WHERE transfer_id = ?",
                String.class, transferId);
    }
}