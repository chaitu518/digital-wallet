package com.naga.wallet.llm;

public interface LlmClient {
    String complete(String systemPrompt, String userPrompt);
}