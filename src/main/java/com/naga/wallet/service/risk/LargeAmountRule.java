package com.naga.wallet.service.risk;

import com.naga.wallet.model.RiskRule;
import org.springframework.stereotype.Component;

@Component
public class LargeAmountRule implements RiskRuleEvaluator {

    @Override
    public String code() {
        return "LARGE_AMOUNT";
    }

    @Override
    public boolean fires(RiskRule rule, long fromAccountId, long amount) {
        return amount >= rule.amountThreshold();
    }
}