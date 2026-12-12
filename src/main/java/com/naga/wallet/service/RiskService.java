package com.naga.wallet.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.naga.wallet.dto.RiskDecision;
import com.naga.wallet.dto.RiskDecision.FiredRule;
import com.naga.wallet.model.RiskRule;
import com.naga.wallet.repository.RiskRepository;
import com.naga.wallet.service.risk.RiskRuleEvaluator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class RiskService {

    private static final Logger log = LoggerFactory.getLogger(RiskService.class);

    private final RiskRepository riskRepository;
    private final Map<String, RiskRuleEvaluator> evaluatorsByCode;

    // Spring finds EVERY @Component that implements RiskRuleEvaluator and passes them all in
    public RiskService(RiskRepository riskRepository, List<RiskRuleEvaluator> evaluators) {
        this.riskRepository = riskRepository;
        this.evaluatorsByCode = evaluators.stream()
                .collect(Collectors.toMap(RiskRuleEvaluator::code, Function.identity()));
    }

    public RiskDecision evaluate(long fromAccountId, long amount) {
        List<FiredRule> fired = new ArrayList<>();

        for (RiskRule rule : riskRepository.findEnabledRules()) {
            RiskRuleEvaluator evaluator = evaluatorsByCode.get(rule.code());
            if (evaluator == null) {
                log.warn("No evaluator for risk rule {}, skipping it", rule.code());
                continue;
            }
            if (evaluator.fires(rule, fromAccountId, amount)) {
                fired.add(new FiredRule(rule.code(), rule.action()));
            }
        }
        return new RiskDecision(fired);
    }
}