package com.naga.wallet.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "wallet.llm.provider", havingValue = "openrouter")
public class OpenRouterLlmClient implements LlmClient {

    private static final URI ENDPOINT = URI.create("https://openrouter.ai/api/v1/chat/completions");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final JsonMapper jsonMapper;
    private final String apiKey;
    private final String model;

    public OpenRouterLlmClient(JsonMapper jsonMapper,
                               @Value("${OPENAI_API_KEY:}") String apiKey,
                               @Value("${wallet.llm.model}") String model) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("wallet.llm.provider=openrouter but OPENAI_API_KEY is not set");
        }
        this.jsonMapper = jsonMapper;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        String body = jsonMapper.writeValueAsString(Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt))));

        HttpRequest request = HttpRequest.newBuilder(ENDPOINT)
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)        // ← the key is used here, and only here
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("LLM call failed with HTTP " + response.statusCode());
            }
            ChatResponse parsed = jsonMapper.readValue(response.body(), ChatResponse.class);
            return parsed.choices().get(0).message().content();
        } catch (IOException e) {
            throw new IllegalStateException("LLM call failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM call interrupted", e);
        }
    }

    // Only the parts of OpenRouter's reply we need
    record ChatResponse(List<Choice> choices) {}
    record Choice(Message message) {}
    record Message(String role, String content) {}
}