package com.krikbuzz.live.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window per-user rate limiter (default: 5 messages per 10 seconds).
 */
@Service
public class RateLimitService {

    private final int maxRequests;
    private final long windowMs;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public RateLimitService(
            @Value("${app.chat.rate-limit-max:5}") int maxRequests,
            @Value("${app.chat.rate-limit-window-seconds:10}") int windowSeconds
    ) {
        this.maxRequests = maxRequests;
        this.windowMs = windowSeconds * 1000L;
    }

    public boolean allow(String key) {
        return allowAt(key, System.currentTimeMillis());
    }

    public boolean allowAt(String key, long nowMs) {
        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = nowMs - windowMs;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                return false;
            }
            timestamps.addLast(nowMs);
            return true;
        }
    }

    public int getMaxRequests() {
        return maxRequests;
    }

    public long getWindowSeconds() {
        return windowMs / 1000L;
    }
}
