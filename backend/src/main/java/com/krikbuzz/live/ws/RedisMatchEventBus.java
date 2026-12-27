package com.krikbuzz.live.ws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisMatchEventBus implements MatchEventBus {

    private static final Logger log = LoggerFactory.getLogger(RedisMatchEventBus.class);

    private final StringRedisTemplate redisTemplate;
    private final MatchWebSocketHandler webSocketHandler;
    private final String channelPrefix;

    public RedisMatchEventBus(
            StringRedisTemplate redisTemplate,
            MatchWebSocketHandler webSocketHandler,
            @Value("${app.redis.channel-prefix:krikbuzz:match:}") String channelPrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.webSocketHandler = webSocketHandler;
        this.channelPrefix = channelPrefix;
    }

    @Override
    public void publish(String matchId, String eventJson) {
        try {
            redisTemplate.convertAndSend(channelPrefix + matchId, eventJson);
        } catch (Exception ex) {
            log.warn("Redis publish failed for match {}, falling back to local fan-out: {}", matchId, ex.getMessage());
            webSocketHandler.fanOutLocal(matchId, eventJson);
        }
    }
}
