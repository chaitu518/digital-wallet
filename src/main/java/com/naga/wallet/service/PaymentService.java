package com.naga.wallet.service;

import com.naga.wallet.repository.IdempotencyKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentService {
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final TransferService transferService;
    public PaymentService(IdempotencyKeyRepository idempotencyKeyRepository, TransferService transferService) {
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.transferService = transferService;
    }
    @Transactional
    public String executeNewTransfer(long userId, UUID key,String requestHash,long fromAccountId,long toAccountId,long amount) {
        // Claim the key FIRST. If it already exists, this throws DuplicateKeyException,
        //    the whole transaction rolls back, and no money moves.
        idempotencyKeyRepository.insert(userId, key, requestHash);

        // 2. Move the money (joins this same transaction).
        long transferId = transferService.transfer(fromAccountId, toAccountId, amount);

        // 3. Save the response on the key row, so a retry can replay it exactly.
        String responseBody = "{\"transferId\":" + transferId + ",\"status\":\"COMPLETED\"}";
        idempotencyKeyRepository.markCompleted(userId, key, 201, responseBody);

        return responseBody;
    }
}
