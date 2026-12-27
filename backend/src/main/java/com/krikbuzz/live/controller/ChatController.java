package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.MatchDtos.ChatRequest;
import com.krikbuzz.live.model.ChatMessage;
import com.krikbuzz.live.security.AuthUser;
import com.krikbuzz.live.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches/{id}/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping
    public Map<String, Object> getChat(
            @PathVariable String id,
            @RequestParam(name = "limit", defaultValue = "50") int limit
    ) {
        List<ChatMessage> messages = chatService.getRecentMessages(id, limit);
        return Map.of("matchId", id, "messages", messages);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> postChat(
            @PathVariable String id,
            @AuthenticationPrincipal AuthUser user,
            @Valid @RequestBody ChatRequest request
    ) {
        ChatMessage saved = chatService.postMessage(id, user, request.text());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", saved));
    }
}
