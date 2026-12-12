package com.naga.wallet.service.risk;

import com.naga.wallet.model.RiskRule;

public interface RiskRuleEvaluator {

    // Which row in risk_rules this class handles, e.g. "LARGE_AMOUNT"
    String code();

    // Does this rule fire for this transfer? Thresholds come from the database row.
    boolean fires(RiskRule rule, long fromAccountId, long amount);
}