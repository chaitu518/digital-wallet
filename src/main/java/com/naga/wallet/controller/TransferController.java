package com.naga.wallet.controller;

import com.naga.wallet.dto.StoredResponse;
import com.naga.wallet.dto.TransferRequest;
import com.naga.wallet.dto.WalletAmountRequest;
import com.naga.wallet.service.IdempotentTransferService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class TransferController {

    private final IdempotentTransferService idempotentTransferService;

    public TransferController(IdempotentTransferService idempotentTransferService) {
        this.idempotentTransferService = idempotentTransferService;
    }

    @PostMapping("/users/{userId}/transfer")
    public ResponseEntity<String> transfer(
            @PathVariable long userId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody TransferRequest request) {

        StoredResponse response = idempotentTransferService.transfer(userId, idempotencyKey, request);
        return toResponse(response);
    }

    @PostMapping("/users/{userId}/topups")
    public ResponseEntity<String> topUp(@PathVariable long userId,
                                        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                        @RequestBody WalletAmountRequest request) {
        return toResponse(idempotentTransferService.topUp(userId, idempotencyKey, request.walletId(), request.amount()));
    }

    @PostMapping("/users/{userId}/withdrawals")
    public ResponseEntity<String> withdraw(@PathVariable long userId,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                           @RequestBody WalletAmountRequest request) {
        return toResponse(idempotentTransferService.withdraw(userId, idempotencyKey, request.walletId(), request.amount()));
    }

    private ResponseEntity<String> toResponse(StoredResponse response) {
        return ResponseEntity.status(response.statusCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response.body());
    }
}