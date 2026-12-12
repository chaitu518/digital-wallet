package com.naga.wallet.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import com.naga.wallet.TestcontainersConfiguration;
import com.naga.wallet.dto.StoredResponse;
import com.naga.wallet.dto.TransferRequest;
import com.naga.wallet.exception.AccountNotOwnedException;
import com.naga.wallet.exception.IdempotencyKeyReusedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class IdempotencyAcceptanceTest {

    static final long ASHA_USER = 1;
    static final long ASHA_WALLET = 4;
    static final long RAHUL_WALLET = 6;

    @Autowired IdempotentTransferService service;
    @Autowired JdbcTemplate jdbc;

    long transfersBefore;

    @BeforeEach
    void setUp() {
        jdbc.update("UPDATE accounts SET balance = 50000 WHERE id = ?", ASHA_WALLET);  // ₹500
        jdbc.update("UPDATE accounts SET balance = 0 WHERE id = ?", RAHUL_WALLET);
        transfersBefore = countTransfers();
    }

    @Test
    void sameRequestFiveTimes_createsOneTransfer_andFiveIdenticalResponses() {
        String key = UUID.randomUUID().toString();
        TransferRequest request = new TransferRequest(ASHA_WALLET, RAHUL_WALLET, 1000);

        List<StoredResponse> responses = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            responses.add(service.transfer(ASHA_USER, key, request));
        }

        assertEquals(1, countTransfers() - transfersBefore);
        for (StoredResponse r : responses) {
            assertEquals(responses.get(0), r);
        }
        assertEquals(49000L, balance(ASHA_WALLET));
    }

    @Test
    void sameKeyTenTimesInParallel_createsExactlyOneTransfer() throws Exception {
        String key = UUID.randomUUID().toString();
        TransferRequest request = new TransferRequest(ASHA_WALLET, RAHUL_WALLET, 1000);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<StoredResponse>> futures = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                startGun.await();
                return service.transfer(ASHA_USER, key, request);
            }));
        }
        startGun.countDown();

        List<StoredResponse> responses = new ArrayList<>();
        for (Future<StoredResponse> f : futures) {
            responses.add(f.get());
        }
        pool.shutdown();

        assertEquals(1, countTransfers() - transfersBefore);
        for (StoredResponse r : responses) {
            assertEquals(responses.get(0), r);
        }
        assertEquals(49000L, balance(ASHA_WALLET));
    }

    @Test
    void sameKeyDifferentAmount_isRejected_andNoExtraMoneyMoves() {
        String key = UUID.randomUUID().toString();

        service.transfer(ASHA_USER, key, new TransferRequest(ASHA_WALLET, RAHUL_WALLET, 1000));

        assertThrows(IdempotencyKeyReusedException.class, () ->
                service.transfer(ASHA_USER, key, new TransferRequest(ASHA_WALLET, RAHUL_WALLET, 2000)));

        assertEquals(1, countTransfers() - transfersBefore);
        assertEquals(49000L, balance(ASHA_WALLET));
    }

    @Test
    void cannotSendFromSomeoneElsesWallet() {
        long rahulUser = 2;
        TransferRequest stealFromAsha = new TransferRequest(ASHA_WALLET, RAHUL_WALLET, 1000);

        assertThrows(AccountNotOwnedException.class,
                () -> service.transfer(rahulUser, UUID.randomUUID().toString(), stealFromAsha));

        assertEquals(0, countTransfers() - transfersBefore);
        assertEquals(50000L, balance(ASHA_WALLET));
    }

    private long countTransfers() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM transfers", Long.class);
    }

    private long balance(long accountId) {
        return jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?", Long.class, accountId);
    }
}