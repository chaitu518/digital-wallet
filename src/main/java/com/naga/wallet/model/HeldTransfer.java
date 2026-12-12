package com.naga.wallet.model;

public record HeldTransfer(long id, String status, long amount, long fromAccountId, long toAccountId) {}