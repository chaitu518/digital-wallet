package com.naga.wallet.exception;

public class ReconciliationAlreadyRunningException extends RuntimeException {
    public ReconciliationAlreadyRunningException() { super("A reconciliation run is already in progress"); }
}