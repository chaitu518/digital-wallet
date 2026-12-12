package com.naga.wallet.dto;

public record TransferRequest(long fromAccountId,long toAccountId,long amount) {}
