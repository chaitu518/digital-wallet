package com.naga.wallet.service;

import java.util.UUID;

import com.naga.wallet.dto.StoredResponse;
import com.naga.wallet.dto.TransferRequest;
import com.naga.wallet.exception.IdempotencyKeyReusedException;
import com.naga.wallet.exception.InvalidIdempotencyKeyException;
import com.naga.wallet.model.IdempotencyRecord;
import com.naga.wallet.repository.IdempotencyKeyRepository;
import com.naga.wallet.util.RequestHasher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class IdempotentTransferService {

    private final PaymentService paymentService;
    private final IdempotencyKeyRepository idempotencyKeyRepository;

    public IdempotentTransferService(PaymentService paymentService,
                                     IdempotencyKeyRepository idempotencyKeyRepository) {
        this.paymentService = paymentService;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
    }

    // No @Transactional here on purpose: the replay must run after PaymentService's transaction rolls back.
    public StoredResponse handle(long userId, String keyHeader, TransferRequest request) {
        UUID key = parseKey(keyHeader);
        String requestHash = RequestHasher.sha256(
                request.fromAccountId() + "|" + request.toAccountId() + "|" + request.amount());

        try {
            String body = paymentService.executeNewTransfer(
                    userId, key, requestHash,
                    request.fromAccountId(), request.toAccountId(), request.amount());
            return new StoredResponse(201, body);

        } catch (DuplicateKeyException e) {
            IdempotencyRecord saved = idempotencyKeyRepository.find(userId, key);
            if (!saved.requestHash().equals(requestHash)) {
                throw new IdempotencyKeyReusedException();
            }
            return new StoredResponse(saved.responseCode(), saved.responseBody());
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