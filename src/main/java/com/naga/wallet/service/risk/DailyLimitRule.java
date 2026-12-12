package com.naga.wallet.service.risk;

import com.naga.wallet.model.RiskRule;
import com.naga.wallet.repository.RiskRepository;
import org.springframework.stereotype.Component;

@Component
public class DailyLimitRule implements RiskRuleEvaluator {

    private final RiskRepository riskRepository;

    public DailyLimitRule(RiskRepository riskRepository) {
        this.riskRepository = riskRepository;
    }

    @Override
    public String code() {
        return "DAILY_LIMIT";
    }

    @Override
    public boolean fires(RiskRule rule, long fromAccountId, long amount) {
        long alreadySent = riskRepository.amountSentSince(fromAccountId, rule.windowMinutes());
        return alreadySent + amount > rule.amountThreshold();
    }
}