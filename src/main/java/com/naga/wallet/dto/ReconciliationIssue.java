package com.naga.wallet.model;

public record ReconciliationIssue(String checkName, Long entityId, Long expected, Long actual) {}