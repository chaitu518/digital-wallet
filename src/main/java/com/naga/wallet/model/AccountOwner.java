package com.naga.wallet.model;

public record AccountOwner(Long userId, String kind) {}   // userId is null for system accounts