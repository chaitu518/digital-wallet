package com.naga.wallet.service;

import java.util.UUID;

import com.naga.wallet.dto.StoredResponse;
import com.naga.wallet.dto.TransferRequest;
import com.naga.wallet.exception.AccountNotOwnedException;
import com.naga.wallet.exception.IdempotencyKeyReusedException;
import com.naga.wallet.exception.InvalidIdempotencyKeyException;
import com.naga.wallet.model.AccountOwner;
import com.naga.wallet.model.IdempotencyRecord;
import com.naga.wallet.repository.AccountRepository;
import com.naga.wallet.repository.IdempotencyKeyRepository;
import com.naga.wallet.util.RequestHasher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class IdempotentTransferService {

    private final PaymentService paymentService;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    AccountRepository accountRepository;

    public IdempotentTransferService(PaymentService paymentService,
                                     IdempotencyKeyRepository idempotencyKeyRepository,AccountRepository accountRepository) {
        this.paymentService = paymentService;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.accountRepository = accountRepository;
    }

    // No @Transactional here on purpose: the replay must run after PaymentService's transaction rolls back.
    public StoredResponse transfer(long userId, String keyHeader, TransferRequest request) {
        requireOwnedWallet(userId, request.fromAccountId());
        requireUserWallet(request.toAccountId());
        return execute(userId, keyHeader, "PEER_TRANSFER",
                request.fromAccountId(), request.toAccountId(), request.amount());
    }

    public StoredResponse topUp(long userId, String keyHeader, long walletId, long amount) {
        requireOwnedWallet(userId, walletId);
        long cashIn = accountRepository.findSystemAccountId("CASH_IN");
        return execute(userId, keyHeader, "TOP_UP", cashIn, walletId, amount);
    }

    public StoredResponse withdraw(long userId, String keyHeader, long walletId, long amount) {
        requireOwnedWallet(userId, walletId);
        long cashOut = accountRepository.findSystemAccountId("CASH_OUT");
        return execute(userId, keyHeader, "WITHDRAWAL", walletId, cashOut, amount);
    }

    private StoredResponse execute(long userId, String keyHeader, String type, long from, long to, long amount) {
        UUID key = parseKey(keyHeader);
        String requestHash = RequestHasher.sha256(type + "|" + from + "|" + to + "|" + amount);

        try {
            return paymentService.executeNewTransfer(userId, key, requestHash, type, from, to, amount);
        } catch (DuplicateKeyException e) {
            IdempotencyRecord saved = idempotencyKeyRepository.find(userId, key);
            if (!saved.requestHash().equals(requestHash)) {
                throw new IdempotencyKeyReusedException();
            }
            return new StoredResponse(saved.responseCode(), saved.responseBody());
        }
    }

    private void requireOwnedWallet(long userId, long accountId) {
        AccountOwner owner = accountRepository.findOwner(accountId);
        if (!"USER_WALLET".equals(owner.kind()) || owner.userId() == null || owner.userId() != userId) {
            throw new AccountNotOwnedException(accountId);
        }
    }

    private void requireUserWallet(long accountId) {
        if (!"USER_WALLET".equals(accountRepository.findOwner(accountId).kind())) {
            throw new IllegalArgumentException("Transfers can only be sent to a user wallet");
        }
    }


    private UUID parseKey(String keyHeader) {
        if (keyHeader == null) {
            throw new InvalidIdempotencyKeyException();
        }
        try {
            return UUID.fromString(keyHeader);
        } catch (IllegalArgumentException e) {
            throw new InvalidIdempotencyKeyException();
        }
    }
}