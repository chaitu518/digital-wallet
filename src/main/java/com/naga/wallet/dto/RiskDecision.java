package com.naga.wallet.dto;

import java.util.List;

public record RiskDecision(List<FiredRule> firedRules) {

    public record FiredRule(String code, String action) {}

    // Hold the transfer if ANY fired rule says HOLD
    public boolean shouldHold() {
        return firedRules.stream().anyMatch(r -> r.action().equals("HOLD"));
    }
}