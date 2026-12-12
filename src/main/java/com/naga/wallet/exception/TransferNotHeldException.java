package com.naga.wallet.exception;

public class TransferNotHeldException extends RuntimeException {
    public TransferNotHeldException(long transferId, String status) {
        super("Transfer " + transferId + " is " + status + ", not HELD");
    }
}