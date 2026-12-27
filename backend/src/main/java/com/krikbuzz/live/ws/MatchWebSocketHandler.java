package com.krikbuzz.live.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.repository.BallRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executor;

@Component
public class MatchWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MatchWebSocketHandler.class);

    private final ConcurrentHashMap<String, Set<WsClientSession>> rooms = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, WsClientSession> sessionsById = new ConcurrentHashMap<>();

    private final BallRepository ballRepository;
    private final ObjectMapper objectMapper;
    private final Executor wsFanoutExecutor;

    public MatchWebSocketHandler(
            BallRepository ballRepository,
            ObjectMapper objectMapper,
            @Qualifier("wsFanoutExecutor") Executor wsFanoutExecutor
    ) {
        this.ballRepository = ballRepository;
        this.objectMapper = objectMapper;
        this.wsFanoutExecutor = wsFanoutExecutor;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        URI uri = session.getUri();
        String matchId = extractQueryParam(uri, "matchId", "demo");
        long sinceSeq = parseLong(extractQueryParam(uri, "since", "0"), 0L);
        if (sinceSeq < 0) sinceSeq = 0L;

        WsClientSession client = new WsClientSession(session, matchId, sinceSeq, objectMapper);
        sessionsById.put(session.getId(), client);
        // Register in room BEFORE querying DB so any live ball fired during replay gets buffered, never missed!
        rooms.computeIfAbsent(matchId, k -> new CopyOnWriteArraySet<>()).add(client);

        try {
            List<Ball> missed = ballRepository.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(matchId, sinceSeq);
            for (Ball ball : missed) {
                Map<String, Object> msg = toBallMessage(ball, true);
                client.sendReplayBall(ball.getSeq(), objectMapper.writeValueAsString(msg));
            }
            client.finishReplay();
            client.deliverObject(Map.of(
                    "type", "connected",
                    "matchId", matchId,
                    "replayedCount", missed.size(),
                    "since", sinceSeq
            ));
        } catch (Exception ex) {
            log.warn("Replay failed for WS session {} on match {}: {}", session.getId(), matchId, ex.getMessage());
            client.finishReplay();
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        if ("ping".equalsIgnoreCase(payload.trim())) {
            WsClientSession client = sessionsById.get(session.getId());
            if (client != null) {
                client.deliverEvent("{\"type\":\"pong\"}");
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        removeSession(session.getId());
    }

    private void removeSession(String sessionId) {
        WsClientSession removed = sessionsById.remove(sessionId);
        if (removed != null) {
            Set<WsClientSession> room = rooms.get(removed.getMatchId());
            if (room != null) {
                room.remove(removed);
                if (room.isEmpty()) {
                    rooms.remove(removed.getMatchId(), room);
                }
            }
        }
    }

    /**
     * Fan out a serialized JSON event to all local sessions subscribed to matchId.
     * Called directly by LocalMatchEventBus or from RedisMessageListenerContainer when Redis is enabled.
     */
    public void fanOutLocal(String matchId, String eventJson) {
        Set<WsClientSession> room = rooms.get(matchId);
        if (room == null || room.isEmpty()) {
            return;
        }

        boolean isBall = false;
        long seq = -1L;
        try {
            JsonNode node = objectMapper.readTree(eventJson);
            if ("ball".equals(node.path("type").asText()) && node.has("seq")) {
                isBall = true;
                seq = node.get("seq").asLong(-1L);
            }
        } catch (Exception ignored) {
        }

        final boolean finalIsBall = isBall;
        final long finalSeq = seq;
        for (WsClientSession client : room) {
            if (!client.isOpen()) {
                removeSession(client.getId());
                continue;
            }
            wsFanoutExecutor.execute(() -> {
                if (finalIsBall && finalSeq >= 0) {
                    client.deliverLiveBall(finalSeq, eventJson);
                } else {
                    client.deliverEvent(eventJson);
                }
            });
        }
    }

    public Map<String, Object> toBallMessage(Ball ball, boolean replayed) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "ball");
        msg.put("seq", ball.getSeq());
        msg.put("matchId", ball.getMatchId());
        msg.put("round", ball.getRound());
        msg.put("innings", ball.getInnings());
        msg.put("over", ball.getOver());
        msg.put("ballInOver", ball.getBallInOver());
        msg.put("overLabel", ball.getOverLabel());
        msg.put("battingTeam", ball.getBattingTeam());
        msg.put("bowlingTeam", ball.getBowlingTeam());
        msg.put("batter", ball.getBatter());
        msg.put("nonStriker", ball.getNonStriker());
        msg.put("bowler", ball.getBowler());
        msg.put("runsBat", ball.getRunsBat());
        msg.put("runsExtra", ball.getRunsExtra());
        msg.put("totalRuns", ball.getTotalRuns());
        msg.put("extraType", ball.getExtraType());
        msg.put("legalBall", ball.isLegalBall());
        msg.put("wicket", ball.isWicket());
        msg.put("wicketType", ball.getWicketType());
        msg.put("dismissedBatter", ball.getDismissedBatter());
        msg.put("inningsRuns", ball.getInningsRuns());
        msg.put("inningsWickets", ball.getInningsWickets());
        msg.put("inningsLegalBalls", ball.getInningsLegalBalls());
        msg.put("scoreText", ball.getScoreText());
        msg.put("eventBadge", ball.getEventBadge());
        msg.put("commentary", ball.getCommentary());
        msg.put("commentarySource", ball.getCommentarySource());
        msg.put("replayed", replayed);
        msg.put("createdAt", ball.getCreatedAt() != null ? ball.getCreatedAt().toString() : null);
        return msg;
    }

    public int getActiveConnections(String matchId) {
        Set<WsClientSession> room = rooms.get(matchId);
        return room == null ? 0 : room.size();
    }

    public int getTotalActiveConnections() {
        return sessionsById.size();
    }

    private String extractQueryParam(URI uri, String key, String defaultValue) {
        if (uri == null) return defaultValue;
        String value = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst(key);
        return (value == null || value.isBlank()) ? defaultValue : value.trim();
    }

    private long parseLong(String val, long defaultVal) {
        try {
            return Long.parseLong(val);
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }
}
