package com.krikbuzz.live.config;

import com.krikbuzz.live.ws.MatchWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Enables Redis pub/sub fan-out across multiple backend instances (G1).
 * Supports both:
 * - REDIS_URL (e.g. rediss://default:<password>@<host>:6379 for Upstash Redis TLS)
 * - REDIS_HOST / REDIS_PORT / REDIS_PASSWORD (for local Docker Compose Redis)
 * Activate with REDIS_ENABLED=true.
 */
@Configuration
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisConfig.class);

    @Bean
    public LettuceConnectionFactory redisConnectionFactory(
            @Value("${app.redis.url:}") String redisUrl,
            @Value("${spring.data.redis.host:localhost}") String host,
            @Value("${spring.data.redis.port:6379}") int port,
            @Value("${spring.data.redis.password:}") String password
    ) {
        if (redisUrl != null && !redisUrl.isBlank()) {
            URI uri = URI.create(redisUrl.trim());
            boolean useSsl = "rediss".equalsIgnoreCase(uri.getScheme());
            String uriHost = uri.getHost();
            int uriPort = uri.getPort() > 0 ? uri.getPort() : 6379;

            RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(uriHost, uriPort);
            String userInfo = uri.getUserInfo();
            if (userInfo != null && !userInfo.isBlank()) {
                int colon = userInfo.indexOf(':');
                if (colon >= 0) {
                    String user = userInfo.substring(0, colon);
                    String pass = userInfo.substring(colon + 1);
                    if (!user.isEmpty() && !"default".equals(user)) {
                        config.setUsername(user);
                    }
                    if (!pass.isEmpty()) {
                        config.setPassword(RedisPassword.of(pass));
                    }
                } else {
                    config.setPassword(RedisPassword.of(userInfo));
                }
            }

            LettuceClientConfiguration.LettuceClientConfigurationBuilder clientBuilder =
                    LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(3));
            if (useSsl) {
                clientBuilder.useSsl();
            }

            log.info("Configuring Redis pub/sub via URL to {}:{} (ssl={})", uriHost, uriPort, useSsl);
            return new LettuceConnectionFactory(config, clientBuilder.build());
        }

        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host, port);
        if (password != null && !password.isBlank()) {
            config.setPassword(RedisPassword.of(password));
        }
        log.info("Configuring Redis pub/sub connection to {}:{}", host, port);
        return new LettuceConnectionFactory(config);
    }

    @Bean
    public StringRedisTemplate stringRedisTemplate(LettuceConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            LettuceConnectionFactory connectionFactory,
            MatchWebSocketHandler webSocketHandler,
            @Value("${app.redis.channel-prefix:krikbuzz:match:}") String channelPrefix
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) -> {
            String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
            String payload = new String(message.getBody(), StandardCharsets.UTF_8);
            String matchId = channel.startsWith(channelPrefix)
                    ? channel.substring(channelPrefix.length())
                    : channel;
            webSocketHandler.fanOutLocal(matchId, payload);
        }, new PatternTopic(channelPrefix + "*"));
        log.info("Subscribed to Redis pattern topic {}*", channelPrefix);
        return container;
    }
}
