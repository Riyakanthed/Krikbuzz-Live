package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.dto.MatchDtos.LeaderboardEntry;
import com.krikbuzz.live.dto.MatchDtos.PredictionRequest;
import com.krikbuzz.live.exception.ApiException;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.model.Prediction;
import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.repository.PredictionRepository;
import com.krikbuzz.live.security.AuthUser;
import com.krikbuzz.live.ws.MatchEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PredictionService {

    private static final Logger log = LoggerFactory.getLogger(PredictionService.class);
    private static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");

    private final PredictionRepository predictionRepository;
    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final MatchEventBus eventBus;
    private final ObjectMapper objectMapper;

    public PredictionService(
            PredictionRepository predictionRepository,
            MatchRepository matchRepository,
            BallRepository ballRepository,
            MatchEventBus eventBus,
            ObjectMapper objectMapper
    ) {
        this.predictionRepository = predictionRepository;
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.eventBus = eventBus;
        this.objectMapper = objectMapper;
    }

    public Prediction submitPrediction(String matchId, AuthUser user, PredictionRequest request) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));

        if (!BUCKETS.contains(request.bucket())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid bucket. Must be 0-5, 6-10, or 11+");
        }

        if (request.over() > match.getOversLimit()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Over " + request.over() + " exceeds match limit of " + match.getOversLimit() + " overs");
        }

        if (request.innings() < match.getCurrentInnings()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Innings " + request.innings() + " is already finished and locked");
        }

        // Locking check: an over is locked once its FIRST ball has been bowled!
        if (request.innings() == match.getCurrentInnings()) {
            List<Ball> startedBalls = ballRepository.findByMatchIdAndRoundAndInningsAndOverOrderBySeqAsc(
                    matchId, match.getCurrentRound(), request.innings(), request.over()
            );
            if (!startedBalls.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Predictions for innings " + request.innings() + " over " + request.over() + " are locked (over already started)");
            }
        }

        // Also check prior duplicate before inserting
        var existing = predictionRepository.findByMatchIdAndRoundAndUserIdAndInningsAndOver(
                matchId, match.getCurrentRound(), user.id(), request.innings(), request.over()
        );
        if (existing.isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You have already submitted a prediction for innings " + request.innings() + " over " + request.over());
        }

        Prediction prediction = new Prediction();
        prediction.setMatchId(matchId);
        prediction.setRound(match.getCurrentRound());
        prediction.setUserId(user.id());
        prediction.setUserName(user.name());
        prediction.setInnings(request.innings());
        prediction.setOver(request.over());
        prediction.setBucket(request.bucket());
        prediction.setScored(false);
        prediction.setOutcome("PENDING");
        prediction.setCreatedAt(Instant.now());

        try {
            return predictionRepository.save(prediction);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You have already submitted a prediction for innings " + request.innings() + " over " + request.over());
        }
    }

    /**
     * Score all unscored predictions for a completed over and broadcast updated leaderboard.
     */
    public int scoreCompletedOver(String matchId, int round, int innings, int over, int actualRuns) {
        List<Prediction> pending = predictionRepository.findByMatchIdAndRoundAndInningsAndOverAndScoredFalse(
                matchId, round, innings, over
        );
        if (pending.isEmpty()) {
            return 0;
        }

        String actualBucket = toBucket(actualRuns);
        Instant now = Instant.now();

        for (Prediction p : pending) {
            int pts = computePoints(p.getBucket(), actualBucket);
            p.setActualRuns(actualRuns);
            p.setActualBucket(actualBucket);
            p.setPointsAwarded(pts);
            p.setOutcome(pts == 10 ? "EXACT" : (pts == 3 ? "CLOSE" : "MISS"));
            p.setScored(true);
            p.setScoredAt(now);
            predictionRepository.save(p);
        }

        try {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "leaderboard_update");
            event.put("matchId", matchId);
            event.put("innings", innings);
            event.put("over", over);
            event.put("actualRuns", actualRuns);
            event.put("actualBucket", actualBucket);
            event.put("scoredCount", pending.size());
            event.put("leaderboard", getLeaderboard(matchId));
            eventBus.publish(matchId, objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            log.warn("Failed to broadcast leaderboard update: {}", ex.getMessage());
        }

        return pending.size();
    }

    public List<LeaderboardEntry> getLeaderboard(String matchId) {
        List<Prediction> scored = predictionRepository.findByMatchIdAndScoredTrue(matchId);
        Map<String, MutableStanding> map = new LinkedHashMap<>();
        for (Prediction p : scored) {
            MutableStanding st = map.computeIfAbsent(p.getUserId(), id -> new MutableStanding(id, p.getUserName()));
            st.points += p.getPointsAwarded();
            st.totalPredictions++;
            if (p.getPointsAwarded() == 10) st.exactHits++;
            else if (p.getPointsAwarded() == 3) st.closeHits++;
        }

        List<MutableStanding> sorted = new ArrayList<>(map.values());
        sorted.sort(Comparator
                .comparingInt((MutableStanding s) -> s.points).reversed()
                .thenComparingInt((MutableStanding s) -> s.exactHits).reversed()
                .thenComparing(s -> s.name == null ? "" : s.name, String.CASE_INSENSITIVE_ORDER));

        List<LeaderboardEntry> result = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            MutableStanding s = sorted.get(i);
            result.add(new LeaderboardEntry(i + 1, s.userId, s.name, s.points, s.exactHits, s.closeHits, s.totalPredictions));
        }
        return result;
    }

    public List<Prediction> getUserPredictions(String matchId, String userId) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));
        return predictionRepository.findByMatchIdAndRoundAndUserIdOrderByCreatedAtDesc(
                matchId, match.getCurrentRound(), userId
        );
    }

    public static String toBucket(int runs) {
        if (runs <= 5) return "0-5";
        if (runs <= 10) return "6-10";
        return "11+";
    }

    public static int computePoints(String predictedBucket, String actualBucket) {
        int predIdx = BUCKETS.indexOf(predictedBucket);
        int actualIdx = BUCKETS.indexOf(actualBucket);
        if (predIdx < 0 || actualIdx < 0) return 0;
        int diff = Math.abs(predIdx - actualIdx);
        if (diff == 0) return 10;
        if (diff == 1) return 3;
        return 0;
    }

    private static class MutableStanding {
        final String userId;
        final String name;
        int points;
        int exactHits;
        int closeHits;
        int totalPredictions;

        MutableStanding(String userId, String name) {
            this.userId = userId;
            this.name = name;
        }
    }
}
