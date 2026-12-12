package com.naga.wallet.service.risk;

import com.naga.wallet.model.RiskRule;
import com.naga.wallet.repository.RiskRepository;
import org.springframework.stereotype.Component;

@Component
public class VelocityRule implements RiskRuleEvaluator {

    private final RiskRepository riskRepository;

    public VelocityRule(RiskRepository riskRepository) {
        this.riskRepository = riskRepository;
    }

    @Override
    public String code() {
        return "VELOCITY";
    }

    @Override
    public boolean fires(RiskRule rule, long fromAccountId, long amount) {
        long recentCount = riskRepository.countSentSince(fromAccountId, rule.windowMinutes());
        return recentCount + 1 > rule.countThreshold();
    }
}