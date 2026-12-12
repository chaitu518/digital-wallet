package com.naga.wallet.exception;

import java.util.UUID;

import com.naga.wallet.dto.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidIdempotencyKeyException.class)
    public ResponseEntity<ApiError> invalidKey(InvalidIdempotencyKeyException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", e.getMessage());
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ResponseEntity<ApiError> keyReused(IdempotencyKeyReusedException e) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED", e.getMessage());
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<ApiError> insufficientFunds(InsufficientFundsException e) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_FUNDS", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> badRequest(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, "BAD_REQUEST", e.getMessage());
    }

    @ExceptionHandler(ReconciliationAlreadyRunningException.class)
    public ResponseEntity<ApiError> reconciliationRunning(ReconciliationAlreadyRunningException e) {
        return error(HttpStatus.CONFLICT, "RECONCILIATION_RUNNING", e.getMessage());
    }

    @ExceptionHandler(TransferNotHeldException.class)
    public ResponseEntity<ApiError> notHeld(TransferNotHeldException e) {
        return error(HttpStatus.CONFLICT, "TRANSFER_NOT_HELD", e.getMessage());
    }

    @ExceptionHandler(AccountNotOwnedException.class)
    public ResponseEntity<ApiError> notOwned(AccountNotOwnedException e) {
        return error(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_OWNED", e.getMessage());
    }

    @ExceptionHandler(org.springframework.dao.EmptyResultDataAccessException.class)
    public ResponseEntity<ApiError> notFound(org.springframework.dao.EmptyResultDataAccessException e) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "The requested account or transfer does not exist");
    }

    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class)
    public ResponseEntity<ApiError> duplicate(org.springframework.dao.DuplicateKeyException e) {
        return error(HttpStatus.CONFLICT, "ALREADY_EXISTS", "A record with these details already exists");
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> invalidData(org.springframework.dao.DataIntegrityViolationException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_DATA", "The request breaks a data rule (unknown user, missing field, or invalid value)");
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status)
                .body(new ApiError(code, message, UUID.randomUUID().toString()));
    }
    @ExceptionHandler(UnsupportedQuestionException.class)
    public ResponseEntity<ApiError> unsupportedQuestion(UnsupportedQuestionException e) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "UNSUPPORTED_QUESTION", e.getMessage());
    }



}