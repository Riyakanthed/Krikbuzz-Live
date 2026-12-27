package com.krikbuzz.live.repository;

import com.krikbuzz.live.model.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ChatMessageRepository extends MongoRepository<ChatMessage, String> {
    List<ChatMessage> findByMatchIdOrderByCreatedAtDesc(String matchId, Pageable pageable);
}
