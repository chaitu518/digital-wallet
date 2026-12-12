package com.naga.wallet.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Used unless another provider is configured: no network, no API key, always the same answer
@Component
@ConditionalOnProperty(name = "wallet.llm.provider", havingValue = "mock", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    private volatile String lastUserPrompt;   // lets tests inspect what was sent

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        this.lastUserPrompt = userPrompt;
        return """
               {"explanation": "This transfer triggered a fraud rule. The wallet's recent activity should be checked by a reviewer.",
                "label": "review"}
               """;
    }

    public String lastUserPrompt() {
        return lastUserPrompt;
    }
}