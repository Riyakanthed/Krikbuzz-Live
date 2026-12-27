package com.krikbuzz.live;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.service.AiClientService;
import com.krikbuzz.live.service.ModerationService;
import com.krikbuzz.live.service.RateLimitService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationAndRateLimitTest {

    @Test
    void enforcesFiveMessagesPerTenSeconds() {
        RateLimitService rl = new RateLimitService(5, 10);
        long t0 = 100_000L;

        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allowAt("u1", t0 + i * 500L), "Message " + (i + 1) + " should be allowed");
        }
        assertFalse(rl.allowAt("u1", t0 + 3_000L), "6th message within 10s must be blocked");
        // Another user is unaffected
        assertTrue(rl.allowAt("u2", t0 + 3_000L));
        // After 10s passes, user u1 can post again
        assertTrue(rl.allowAt("u1", t0 + 10_001L));
    }

    @Test
    void blocksAbuseAndAllowsCricketBanter() {
        ObjectMapper om = new ObjectMapper();
        AiClientService fallbackAi = new AiClientService(om, "fallback", "", "", "", "", "", "", 2000);
        ModerationService mod = new ModerationService(fallbackAi, om);

        assertTrue(mod.check("You are an idiot loser!").flagged());
        assertTrue(mod.check("f u c k".replace(" ", "")).flagged());
        assertFalse(mod.check("What a massive six by Kohli! Come on India!").flagged());
        assertFalse(mod.check("Tough over, we need a wicket right now!").flagged());
    }
}
