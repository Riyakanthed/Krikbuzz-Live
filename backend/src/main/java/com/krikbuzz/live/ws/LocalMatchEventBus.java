package com.krikbuzz.live.ws;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "false", matchIfMissing = true)
public class LocalMatchEventBus implements MatchEventBus {

    private final MatchWebSocketHandler webSocketHandler;

    public LocalMatchEventBus(MatchWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    @Override
    public void publish(String matchId, String eventJson) {
        webSocketHandler.fanOutLocal(matchId, eventJson);
    }
}
