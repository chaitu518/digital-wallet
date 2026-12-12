package com.naga.wallet.model;

public record RiskRule(
        String code,
        String action,
        Long amountThreshold,     // nullable
        Integer countThreshold,   // nullable
        Integer windowMinutes) {} // nullable