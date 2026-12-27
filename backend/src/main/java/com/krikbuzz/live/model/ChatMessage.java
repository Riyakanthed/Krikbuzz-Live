package com.krikbuzz.live.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "chat_messages")
@CompoundIndex(name = "chat_match_time_idx", def = "{'matchId': 1, 'createdAt': -1}")
public class ChatMessage {

    @Id
    private String id;

    private String matchId;
    private String userId;
    private String userName;
    private String userRole;
    private String text;
    private Instant createdAt = Instant.now();

    public ChatMessage() {}

    public ChatMessage(String matchId, String userId, String userName, String userRole, String text) {
        this.matchId = matchId;
        this.userId = userId;
        this.userName = userName;
        this.userRole = userRole;
        this.text = text;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getUserRole() { return userRole; }
    public void setUserRole(String userRole) { this.userRole = userRole; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
