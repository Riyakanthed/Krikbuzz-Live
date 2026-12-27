package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lightweight HTTP client for Gemini, Groq, or OpenRouter (OpenAI-compatible).
 * Uses Java 21 HttpClient with strict timeouts so AI calls never hang the server.
 * When no API key is configured (or on rate-limit/error), callers fall back cleanly
 * to deterministic grounded engines.
 */
@Service
public class AiClientService {

    private static final Logger log = LoggerFactory.getLogger(AiClientService.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String provider;
    private final String geminiApiKey;
    private final String geminiModel;
    private final String groqApiKey;
    private final String groqModel;
    private final String openrouterApiKey;
    private final String openrouterModel;
    private final int timeoutMs;

    public AiClientService(
            ObjectMapper objectMapper,
            @Value("${app.ai.provider:auto}") String provider,
            @Value("${app.ai.gemini-api-key:}") String geminiApiKey,
            @Value("${app.ai.gemini-model:gemini-flash-latest}") String geminiModel,
            @Value("${app.ai.groq-api-key:}") String groqApiKey,
            @Value("${app.ai.groq-model:qwen/qwen3.8-27b}") String groqModel,
            @Value("${app.ai.openrouter-api-key:}") String openrouterApiKey,
            @Value("${app.ai.openrouter-model:meta-llama/llama-3.1-8b-instruct:free}") String openrouterModel,
            @Value("${app.ai.timeout-ms:5000}") int timeoutMs
    ) {
        this.objectMapper = objectMapper;
        this.provider = provider == null ? "auto" : provider.trim().toLowerCase();
        this.geminiApiKey = trim(geminiApiKey);
        this.geminiModel = geminiModel;
        this.groqApiKey = trim(groqApiKey);
        this.groqModel = groqModel;
        this.openrouterApiKey = trim(openrouterApiKey);
        this.openrouterModel = openrouterModel;
        this.timeoutMs = Math.max(1500, timeoutMs);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(this.timeoutMs))
                .build();
    }

    public String getActiveProvider() {
        if ("fallback".equals(provider)) return "fallback";
        if ("gemini".equals(provider) && !geminiApiKey.isEmpty()) return "gemini";
        if ("groq".equals(provider) && !groqApiKey.isEmpty()) return "groq";
        if ("openrouter".equals(provider) && !openrouterApiKey.isEmpty()) return "openrouter";
        if ("auto".equals(provider)) {
            if (!geminiApiKey.isEmpty()) return "gemini";
            if (!groqApiKey.isEmpty()) return "groq";
            if (!openrouterApiKey.isEmpty()) return "openrouter";
        }
        return "fallback";
    }

    public boolean isLlmAvailable() {
        return !"fallback".equals(getActiveProvider());
    }

    public Optional<String> complete(String systemPrompt, String userPrompt, int maxTokens) {
        String active = getActiveProvider();
        try {
            return switch (active) {
                case "gemini" -> callGemini(systemPrompt, userPrompt, maxTokens);
                case "groq" -> callOpenAiCompatible(
                        "https://api.groq.com/openai/v1/chat/completions",
                        groqApiKey,
                        groqModel,
                        systemPrompt,
                        userPrompt,
                        maxTokens,
                        false
                );
                case "openrouter" -> callOpenAiCompatible(
                        "https://openrouter.ai/api/v1/chat/completions",
                        openrouterApiKey,
                        openrouterModel,
                        systemPrompt,
                        userPrompt,
                        maxTokens,
                        true
                );
                default -> Optional.empty();
            };
        } catch (Exception ex) {
            log.warn("AI provider {} failed ({}), using grounded fallback", active, ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<String> callGemini(String systemPrompt, String userPrompt, int maxTokens) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                + geminiModel + ":generateContent?key=" + geminiApiKey;

        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of("parts", List.of(Map.of("text", userPrompt)))),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "maxOutputTokens", maxTokens
                )
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.warn("Gemini ({}) returned HTTP {}", geminiModel, response.statusCode());
            return Optional.empty();
        }

        JsonNode root = objectMapper.readTree(response.body());
        String text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
        return text.isBlank() ? Optional.empty() : Optional.of(text.trim());
    }

    private Optional<String> callOpenAiCompatible(
            String url,
            String apiKey,
            String model,
            String systemPrompt,
            String userPrompt,
            int maxTokens,
            boolean openRouterHeaders
    ) throws Exception {
        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.2,
                "max_tokens", maxTokens,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));

        if (openRouterHeaders) {
            builder.header("HTTP-Referer", "https://krikbuzz.live")
                    .header("X-Title", "Krikbuzz Live");
        }

        HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.warn("LLM endpoint {} ({}) returned HTTP {}", url, model, response.statusCode());
            return Optional.empty();
        }

        JsonNode root = objectMapper.readTree(response.body());
        String text = root.path("choices").path(0).path("message").path("content").asText("");
        return text.isBlank() ? Optional.empty() : Optional.of(text.trim());
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
