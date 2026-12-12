package com.naga.wallet.llm;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "wallet.llm.provider", havingValue = "mock", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    private final Map<String, String> questionReplies = new ConcurrentHashMap<>();
    private volatile String lastUserPrompt;

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        this.lastUserPrompt = userPrompt;
        if (systemPrompt.startsWith("STATEMENT_QUESTION_PARSER")) {
            return questionReplies.getOrDefault(userPrompt.trim(), "{\"type\": 0}");
        }
        return """
               {"explanation": "This transfer triggered a fraud rule. The wallet's recent activity should be checked by a reviewer.",
                "label": "review"}
               """;
    }

    // Tests register the JSON the "LLM" should return for a given question
    public void whenAsked(String question, String json) {
        questionReplies.put(question.trim(), json);
    }

    public String lastUserPrompt() {
        return lastUserPrompt;
    }
}