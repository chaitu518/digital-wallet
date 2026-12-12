package com.naga.wallet.exception;

public class AccountNotOwnedException extends RuntimeException {
    public AccountNotOwnedException(long accountId) {
        super("Account " + accountId + " does not belong to this user");
    }
}