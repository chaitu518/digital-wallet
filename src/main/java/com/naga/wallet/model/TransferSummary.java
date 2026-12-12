package com.naga.wallet.model;

import java.time.OffsetDateTime;

public record TransferSummary(long id, String type, String status, long amount,
                              Long fromAccountId, Long toAccountId, String note, OffsetDateTime createdAt) {}