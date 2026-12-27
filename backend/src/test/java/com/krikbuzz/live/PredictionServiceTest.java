package com.krikbuzz.live;

import com.krikbuzz.live.service.PredictionService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PredictionServiceTest {

    @Test
    void mapsRunsToExactBuckets() {
        assertEquals("0-5", PredictionService.toBucket(0));
        assertEquals("0-5", PredictionService.toBucket(5));
        assertEquals("6-10", PredictionService.toBucket(6));
        assertEquals("6-10", PredictionService.toBucket(10));
        assertEquals("11+", PredictionService.toBucket(11));
        assertEquals("11+", PredictionService.toBucket(24));
    }

    @Test
    void scoresExactAdjacentAndMissBuckets() {
        // Exact = 10
        assertEquals(10, PredictionService.computePoints("0-5", "0-5"));
        assertEquals(10, PredictionService.computePoints("6-10", "6-10"));
        assertEquals(10, PredictionService.computePoints("11+", "11+"));

        // Adjacent = 3
        assertEquals(3, PredictionService.computePoints("0-5", "6-10"));
        assertEquals(3, PredictionService.computePoints("6-10", "0-5"));
        assertEquals(3, PredictionService.computePoints("6-10", "11+"));
        assertEquals(3, PredictionService.computePoints("11+", "6-10"));

        // Opposite = 0
        assertEquals(0, PredictionService.computePoints("0-5", "11+"));
        assertEquals(0, PredictionService.computePoints("11+", "0-5"));
    }
}
