package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Two-layer chat moderation:
 * 1. Fast deterministic rule filter (handles clear profanity, slurs, harassment, threats, spam links)
 *    even when LLM is unavailable or slow.
 * 2. Optional LLM classifier for subtle toxicity/abuse returning strict JSON.
 */
@Service
public class ModerationService {

    public record ModerationResult(boolean flagged, String reason, String source) {}

    private static final List<Pattern> BLOCKED_PATTERNS = List.of(
            Pattern.compile("\\b(idiot|stupid|moron|loser|dumbass|asshole|bastard|bitch|fuck|fucker|fucking|shit|bullshit|slut|whore|cunt|dickhead|motherfucker|mc|bc|chutiya|madarchod|behenchod|bhosdike|harami|kutta|kamina|gandu|randi)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(kill yourself|kys|go die|i will kill|beat you up|hurt you|bomb|terrorist)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(hate you|trash player|worthless|scumbag|retard|nigger|faggot)\\b", Pattern.CASE_INSENSITIVE)
    );

    private static final String SYSTEM_PROMPT = """
            You are a strict, fair sports-chat moderator for a live cricket match room.
            Classify whether the user's message contains abuse, hate speech, harassment, slurs, profanity, threats, or explicit spam.
            Passionate cricket banter (like "What a shot!", "Come on India!", "Terrible over, need a wicket!") MUST be allowed.
            Respond ONLY with valid JSON: {"flagged": true or false, "reason": "short reason if flagged, else ok"}.
            """;

    private final AiClientService aiClient;
    private final ObjectMapper objectMapper;

    public ModerationService(AiClientService aiClient, ObjectMapper objectMapper) {
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    public ModerationResult check(String text) {
        if (text == null || text.isBlank()) {
            return new ModerationResult(true, "Empty message", "rules");
        }

        // Normalize leetspeak-like noise lightly for deterministic check
        String normalized = text.replaceAll("[@4]", "a")
                .replaceAll("[$5]", "s")
                .replaceAll("[1!]", "i")
                .replaceAll("0", "o")
                .replaceAll("3", "e");

        for (Pattern pattern : BLOCKED_PATTERNS) {
            if (pattern.matcher(text).find() || pattern.matcher(normalized).find()) {
                return new ModerationResult(true, "Abusive or offensive language is not allowed in fan chat", "rules");
            }
        }

        // LLM check for nuanced abuse / harassment if configured
        if (aiClient.isLlmAvailable()) {
            Optional<String> reply = aiClient.complete(SYSTEM_PROMPT, "Message: " + text, 120);
            if (reply.isPresent()) {
                try {
                    String json = extractJson(reply.get());
                    JsonNode node = objectMapper.readTree(json);
                    if (node.path("flagged").asBoolean(false)) {
                        String reason = node.path("reason").asText("Message flagged for abusive content");
                        return new ModerationResult(true, reason, aiClient.getActiveProvider());
                    }
                    return new ModerationResult(false, "ok", aiClient.getActiveProvider());
                } catch (Exception ignored) {
                    // Fall through to clean result if LLM returned malformed JSON
                }
            }
        }

        return new ModerationResult(false, "ok", "rules");
    }

    private String extractJson(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1);
        }
        return raw;
    }
}
