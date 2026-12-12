package com.naga.wallet.controller;

import com.naga.wallet.dto.StoredResponse;
import com.naga.wallet.dto.TransferRequest;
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

    @PostMapping("/users/{userId}/transfers")
    public ResponseEntity<String> transfer(
            @PathVariable long userId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody TransferRequest request) {

        StoredResponse response = idempotentTransferService.handle(userId, idempotencyKey, request);
        return ResponseEntity.status(response.statusCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response.body());
    }
}