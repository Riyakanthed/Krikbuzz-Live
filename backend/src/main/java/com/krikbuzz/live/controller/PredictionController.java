package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.MatchDtos.LeaderboardEntry;
import com.krikbuzz.live.dto.MatchDtos.PredictionRequest;
import com.krikbuzz.live.model.Prediction;
import com.krikbuzz.live.security.AuthUser;
import com.krikbuzz.live.service.PredictionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches/{id}")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @PostMapping("/predictions")
    public ResponseEntity<Map<String, Object>> submitPrediction(
            @PathVariable String id,
            @AuthenticationPrincipal AuthUser user,
            @Valid @RequestBody PredictionRequest request
    ) {
        Prediction saved = predictionService.submitPrediction(id, user, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("prediction", saved));
    }

    @GetMapping("/predictions/me")
    public Map<String, Object> myPredictions(
            @PathVariable String id,
            @AuthenticationPrincipal AuthUser user
    ) {
        List<Prediction> mine = predictionService.getUserPredictions(id, user.id());
        return Map.of("matchId", id, "predictions", mine);
    }

    @GetMapping("/leaderboard")
    public Map<String, Object> leaderboard(@PathVariable String id) {
        List<LeaderboardEntry> entries = predictionService.getLeaderboard(id);
        return Map.of("matchId", id, "leaderboard", entries);
    }
}
