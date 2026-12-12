package com.naga.wallet.exception;

public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException() { super("Not enough balance for this transfer"); }
}