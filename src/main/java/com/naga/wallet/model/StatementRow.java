package com.naga.wallet.model;

import java.time.OffsetDateTime;

// One completed transfer, seen from the caller's side
public record StatementRow(long transferId, long amount, boolean sent, String counterparty, OffsetDateTime createdAt) {}