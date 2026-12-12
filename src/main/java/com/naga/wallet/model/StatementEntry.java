package com.naga.wallet.model;

import java.time.OffsetDateTime;

public record StatementEntry(
        long entryId,
        long transferId,
        String transferType,
        String direction,
        long amount,
        OffsetDateTime createdAt) {}