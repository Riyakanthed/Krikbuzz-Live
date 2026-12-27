package com.krikbuzz.live.ws;

/**
 * Abstraction for broadcasting match events across WebSocket hub instances.
 * - LocalMatchEventBus: single-node in-memory fan-out (default).
 * - RedisMatchEventBus: publishes to Redis pub/sub so 2+ instances stay in sync (G1).
 */
public interface MatchEventBus {
    void publish(String matchId, String eventJson);
}
