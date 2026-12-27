package com.krikbuzz.live.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

/**
 * Per-client session state machine that guarantees:
 * 1. Every missed ball (seq > since) is replayed in strict ascending seq order BEFORE live balls.
 * 2. Live balls arriving during DB replay are buffered, then deduplicated using lastSentSeq.
 * 3. Concurrent sends are serialized and bounded (ConcurrentWebSocketSessionDecorator) so one
 *    slow client cannot block fan-out to other clients.
 */
public class WsClientSession {

    private static final Logger log = LoggerFactory.getLogger(WsClientSession.class);
    private static final int MAX_PENDING_BUFFER = 500;

    private final WebSocketSession delegate;
    private final String matchId;
    private final ObjectMapper objectMapper;
    private final Object stateLock = new Object();

    private boolean replaying = true;
    private long lastSentSeq;
    private final Deque<PendingBall> pendingLive = new ArrayDeque<>();

    private record PendingBall(long seq, String json) {}

    public WsClientSession(WebSocketSession rawSession, String matchId, long sinceSeq, ObjectMapper objectMapper) {
        // 2s send timeout, 512KB buffer limit per slow client
        this.delegate = new ConcurrentWebSocketSessionDecorator(rawSession, 2000, 512 * 1024);
        this.matchId = matchId;
        this.lastSentSeq = sinceSeq;
        this.objectMapper = objectMapper;
    }

    public String getId() {
        return delegate.getId();
    }

    public String getMatchId() {
        return matchId;
    }

    public boolean isOpen() {
        return delegate.isOpen();
    }

    public void closeSafely() {
        try {
            if (delegate.isOpen()) {
                delegate.close();
            }
        } catch (IOException ignored) {
        }
    }

    /**
     * Send a replayed ball fetched from MongoDB while in replaying mode.
     */
    public void sendReplayBall(long seq, String json) {
        synchronized (stateLock) {
            if (seq <= lastSentSeq) {
                return;
            }
            sendRawLocked(json);
            lastSentSeq = seq;
        }
    }

    /**
     * Finish replay: flush any live balls that arrived during DB read (deduped by lastSentSeq),
     * then switch to LIVE mode.
     */
    public void finishReplay() {
        synchronized (stateLock) {
            while (!pendingLive.isEmpty()) {
                PendingBall pb = pendingLive.pollFirst();
                if (pb.seq() > lastSentSeq) {
                    sendRawLocked(pb.json());
                    lastSentSeq = pb.seq();
                }
            }
            replaying = false;
        }
    }

    /**
     * Deliver a live ball message (either buffered during replay, or sent immediately in LIVE mode).
     */
    public void deliverLiveBall(long seq, String json) {
        synchronized (stateLock) {
            if (replaying) {
                if (pendingLive.size() >= MAX_PENDING_BUFFER) {
                    pendingLive.pollFirst();
                }
                pendingLive.addLast(new PendingBall(seq, json));
                return;
            }
            if (seq <= lastSentSeq) {
                return; // deduplicate already-replayed or out-of-order older seq
            }
            sendRawLocked(json);
            lastSentSeq = seq;
        }
    }

    /**
     * Deliver a non-ball event (chat, commentary update, leaderboard, innings summary, etc.).
     */
    public void deliverEvent(String json) {
        synchronized (stateLock) {
            sendRawLocked(json);
        }
    }

    public void deliverObject(Map<String, Object> payload) {
        try {
            deliverEvent(objectMapper.writeValueAsString(payload));
        } catch (Exception ex) {
            log.warn("Failed to serialize WS payload for session {}", getId(), ex);
        }
    }

    private void sendRawLocked(String json) {
        if (!delegate.isOpen()) {
            return;
        }
        try {
            delegate.sendMessage(new TextMessage(json));
        } catch (Exception ex) {
            log.debug("Closing WS session {} after send failure: {}", getId(), ex.getMessage());
            closeSafely();
        }
    }
}
