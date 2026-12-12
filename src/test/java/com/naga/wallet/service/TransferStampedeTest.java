package com.naga.wallet.service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import com.naga.wallet.TestcontainersConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TransferStampedeTest {

    @Autowired
    TransferService TransferService;

    @Autowired
    JdbcTemplate jdbc;

    @RepeatedTest(20)
    void stampede() throws Exception {
        long asha = 4;     // Asha's main wallet
        long rahul = 6;    // Rahul's main wallet

        // Start state: Asha has ₹500, Rahul has ₹0
        jdbc.update("UPDATE accounts SET balance = 50000 WHERE id = ?", asha);
        jdbc.update("UPDATE accounts SET balance = 0 WHERE id = ?", rahul);

        int requests = 100;
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch startGun = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < requests; i++) {
            futures.add(pool.submit(() -> {
                startGun.await();                                   // wait for the start signal
                try {
                    TransferService.transfer(asha, rahul, 1000);  // ₹10
                    succeeded.incrementAndGet();
                } catch (Exception e) {
                    failed.incrementAndGet();
                }
                return null;
            }));
        }

        startGun.countDown();                // fire: all threads start together
        for (Future<?> f : futures) {
            f.get();                         // wait for every request to finish
        }
        pool.shutdown();

        long ashaBalance = jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?", Long.class, asha);
        long rahulBalance = jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?", Long.class, rahul);

        Long debits = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM ledger_entries WHERE direction = 'DEBIT'", Long.class);
        Long credits = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM ledger_entries WHERE direction = 'CREDIT'", Long.class);

        assertEquals(50, succeeded.get());
        assertEquals(50, failed.get());
        assertEquals(0L, ashaBalance);
        assertEquals(50000L, rahulBalance);
        assertEquals(debits, credits);
    }
}