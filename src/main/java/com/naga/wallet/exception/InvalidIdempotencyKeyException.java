package com.naga.wallet.exception;

public class InvalidIdempotencyKeyException extends RuntimeException {
    public InvalidIdempotencyKeyException() { super("Idempotency-Key header is required and must be a UUID"); }
}