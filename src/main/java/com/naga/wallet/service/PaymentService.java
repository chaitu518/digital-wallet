package com.naga.wallet.service;

import com.naga.wallet.dto.StoredResponse;
import com.naga.wallet.dto.TransferResult;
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
    public StoredResponse executeNewTransfer(long userId, UUID key, String requestHash,String type,
                                             long fromAccountId, long toAccountId, long amount) {
        idempotencyKeyRepository.insert(userId, key, requestHash);

        TransferResult result = transferService.transfer(type,fromAccountId, toAccountId, amount);

        int responseCode = result.status().equals("HELD") ? 202 : 201;
        String responseBody = "{\"transferId\":" + result.transferId() + ",\"status\":\"" + result.status() + "\"}";
        idempotencyKeyRepository.markCompleted(userId, key, responseCode, responseBody);

        return new StoredResponse(responseCode, responseBody);
    }
}
