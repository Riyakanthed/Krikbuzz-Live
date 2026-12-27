package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.exception.ApiException;
import com.krikbuzz.live.model.ChatMessage;
import com.krikbuzz.live.repository.ChatMessageRepository;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.security.AuthUser;
import com.krikbuzz.live.ws.MatchEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final ChatMessageRepository chatRepository;
    private final MatchRepository matchRepository;
    private final RateLimitService rateLimitService;
    private final ModerationService moderationService;
    private final MatchEventBus eventBus;
    private final ObjectMapper objectMapper;

    public ChatService(
            ChatMessageRepository chatRepository,
            MatchRepository matchRepository,
            RateLimitService rateLimitService,
            ModerationService moderationService,
            MatchEventBus eventBus,
            ObjectMapper objectMapper
    ) {
        this.chatRepository = chatRepository;
        this.matchRepository = matchRepository;
        this.rateLimitService = rateLimitService;
        this.moderationService = moderationService;
        this.eventBus = eventBus;
        this.objectMapper = objectMapper;
    }

    public ChatMessage postMessage(String matchId, AuthUser user, String rawText) {
        if (!matchRepository.existsById(matchId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Match not found");
        }

        // 1. Sliding window rate limit (5 messages per 10 seconds per user)
        if (!rateLimitService.allow("chat:" + user.id())) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Rate limit exceeded: max " + rateLimitService.getMaxRequests()
                            + " messages per " + rateLimitService.getWindowSeconds() + " seconds"
            );
        }

        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Message text cannot be empty");
        }

        // 2. AI + rule-based moderation -> HTTP 422 on abuse
        ModerationService.ModerationResult mod = moderationService.check(text);
        if (mod.flagged()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Message blocked by moderation", mod.reason());
        }

        // 3. Persist & broadcast in real time
        ChatMessage saved = chatRepository.save(new ChatMessage(
                matchId,
                user.id(),
                user.name(),
                user.role().lowerName(),
                text
        ));

        try {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "chat");
            event.put("matchId", matchId);
            event.put("message", saved);
            eventBus.publish(matchId, objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            log.warn("Failed to broadcast chat message: {}", ex.getMessage());
        }

        return saved;
    }

    public List<ChatMessage> getRecentMessages(String matchId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        List<ChatMessage> desc = chatRepository.findByMatchIdOrderByCreatedAtDesc(
                matchId, PageRequest.of(0, safeLimit)
        );
        List<ChatMessage> asc = new ArrayList<>(desc);
        Collections.reverse(asc);
        return asc;
    }
}
