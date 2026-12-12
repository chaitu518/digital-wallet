package com.naga.wallet.service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import com.naga.wallet.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;



@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UnsafeTransferStampedeTest {

    @Autowired
    UnsafeTransferService unsafeTransferService;

    @Autowired
    JdbcTemplate jdbc;

    @Test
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
                    unsafeTransferService.transfer(asha, rahul, 1000);  // ₹10
                    succeeded.incrementAndGet();
                } catch (Exception e) {
                if (failed.incrementAndGet() <= 3) {
                    System.out.println("FAILURE: " + e);
                }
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

        System.out.println("==============================");
        System.out.println("Succeeded:      " + succeeded.get() + "   (should be 50)");
        System.out.println("Failed:         " + failed.get() + "   (should be 50)");
        System.out.println("Money sent:     ₹" + succeeded.get() * 10 + "   (Asha only had ₹500)");
        System.out.println("Asha balance:   " + ashaBalance + " paise   (should be 0)");
        System.out.println("Rahul balance:  " + rahulBalance + " paise   (should be 50000)");
        System.out.println("==============================");
    }
}