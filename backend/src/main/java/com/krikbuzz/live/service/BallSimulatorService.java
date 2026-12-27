package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.dto.ScorecardDto.Scorecard;
import com.krikbuzz.live.exception.ApiException;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.Counter;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.ws.MatchEventBus;
import com.krikbuzz.live.ws.MatchWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Always-live cricket ball simulator.
 * - Uses MongoDB atomic findAndModify counter so `seq` is strictly increasing forever per match.
 * - Loops the `demo` match automatically without ever pausing > 3s between balls.
 * - Triggers prediction scoring when an over completes, G2 innings summary when an innings ends,
 *   and async AI commentary WITHOUT blocking the live ball WebSocket fan-out.
 */
@Service
public class BallSimulatorService {

    private static final Logger log = LoggerFactory.getLogger(BallSimulatorService.class);
    private static final List<String> WICKET_TYPES = List.of("CAUGHT", "BOWLED", "LBW", "CAUGHT", "RUN OUT", "STUMPED");

    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final MongoTemplate mongoTemplate;
    private final ScorecardService scorecardService;
    private final PredictionService predictionService;
    private final CommentaryService commentaryService;
    private final InningsSummaryService inningsSummaryService;
    private final MatchEventBus eventBus;
    private final MatchWebSocketHandler webSocketHandler;
    private final ObjectMapper objectMapper;
    private final boolean simulatorEnabled;
    private final int maxRetainedBalls;
    private final Random random = new Random();

    // Per-match lock so scheduled tick and admin step never collide
    private final ConcurrentHashMap<String, Object> matchLocks = new ConcurrentHashMap<>();

    public BallSimulatorService(
            MatchRepository matchRepository,
            BallRepository ballRepository,
            MongoTemplate mongoTemplate,
            ScorecardService scorecardService,
            PredictionService predictionService,
            CommentaryService commentaryService,
            InningsSummaryService inningsSummaryService,
            MatchEventBus eventBus,
            MatchWebSocketHandler webSocketHandler,
            ObjectMapper objectMapper,
            @Value("${app.simulator.enabled:true}") boolean simulatorEnabled,
            @Value("${app.simulator.max-retained-balls:500}") int maxRetainedBalls
    ) {
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.mongoTemplate = mongoTemplate;
        this.scorecardService = scorecardService;
        this.predictionService = predictionService;
        this.commentaryService = commentaryService;
        this.inningsSummaryService = inningsSummaryService;
        this.eventBus = eventBus;
        this.webSocketHandler = webSocketHandler;
        this.objectMapper = objectMapper;
        this.simulatorEnabled = simulatorEnabled;
        this.maxRetainedBalls = maxRetainedBalls;
    }

    @Scheduled(fixedRateString = "${app.simulator.interval-ms:2500}", initialDelay = 2000)
    public void scheduledTick() {
        if (!simulatorEnabled) {
            return;
        }
        List<Match> liveMatches = matchRepository.findByAutoSimulateTrue();
        for (Match m : liveMatches) {
            try {
                bowlNextBall(m.getId());
            } catch (Exception ex) {
                log.warn("Simulator tick failed for match {}: {}", m.getId(), ex.getMessage());
            }
        }
    }

    public Map<String, Object> handleAdminAction(String matchId, String rawAction) {
        String action = (rawAction == null || rawAction.isBlank()) ? "step" : rawAction.trim().toLowerCase();
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));

        return switch (action) {
            case "start" -> {
                match.setAutoSimulate(true);
                match.setStatus("LIVE");
                match.setUpdatedAt(Instant.now());
                matchRepository.save(match);
                yield Map.of("matchId", matchId, "action", "start", "autoSimulate", true, "status", "LIVE");
            }
            case "stop", "pause" -> {
                match.setAutoSimulate(false);
                match.setUpdatedAt(Instant.now());
                matchRepository.save(match);
                yield Map.of("matchId", matchId, "action", "stop", "autoSimulate", false, "status", match.getStatus());
            }
            case "reset" -> {
                Object lock = matchLocks.computeIfAbsent(matchId, k -> new Object());
                synchronized (lock) {
                    startNewRound(match, "New round started by admin");
                    Scorecard sc = scorecardService.computeScorecard(match);
                    yield Map.of("matchId", matchId, "action", "reset", "round", match.getCurrentRound(), "scorecard", sc);
                }
            }
            default -> {
                Ball ball = bowlNextBall(matchId);
                Match updated = matchRepository.findById(matchId).orElse(match);
                Scorecard sc = scorecardService.computeScorecard(updated);
                yield Map.of("matchId", matchId, "action", "step", "ball", ball, "scorecard", sc);
            }
        };
    }

    public Ball bowlNextBall(String matchId) {
        Object lock = matchLocks.computeIfAbsent(matchId, k -> new Object());
        synchronized (lock) {
            Match match = matchRepository.findById(matchId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));

            // If previous round just finished on the last tick, seamlessly loop into a new round!
            if ("COMPLETED".equals(match.getStatus())) {
                startNewRound(match, match.getLastResult());
                match = matchRepository.findById(matchId).orElseThrow();
            }

            int round = match.getCurrentRound();
            int innings = match.getCurrentInnings();
            List<Ball> roundBalls = ballRepository.findByMatchIdAndRoundOrderBySeqAsc(matchId, round);

            List<Ball> inn1Balls = new ArrayList<>();
            List<Ball> currentInnBalls = new ArrayList<>();
            for (Ball b : roundBalls) {
                if (b.getInnings() == 1) inn1Balls.add(b);
                if (b.getInnings() == innings) currentInnBalls.add(b);
            }

            int inn1Runs = inn1Balls.stream().mapToInt(Ball::getTotalRuns).sum();
            int currentRuns = currentInnBalls.stream().mapToInt(Ball::getTotalRuns).sum();
            int currentWickets = (int) currentInnBalls.stream().filter(Ball::isWicket).count();
            int currentLegalBalls = (int) currentInnBalls.stream().filter(Ball::isLegalBall).count();

            // Determine batting / bowling teams and squads
            String battingTeam = innings == 1 ? match.getTeamA() : match.getTeamB();
            String bowlingTeam = innings == 1 ? match.getTeamB() : match.getTeamA();
            List<String> battingSquad = innings == 1 ? match.getTeamAPlayers() : match.getTeamBPlayers();
            List<String> bowlingSquad = innings == 1 ? match.getTeamBPlayers() : match.getTeamAPlayers();

            // Derive striker, non-striker, next batter index from innings balls
            Set<String> dismissed = new HashSet<>();
            for (Ball b : currentInnBalls) {
                if (b.isWicket() && b.getDismissedBatter() != null) {
                    dismissed.add(b.getDismissedBatter());
                }
            }
            int nextBatterIdx = 2;
            String striker = battingSquad.get(0);
            String nonStriker = battingSquad.get(1);

            if (!currentInnBalls.isEmpty()) {
                Ball prev = currentInnBalls.get(currentInnBalls.size() - 1);
                striker = prev.getBatter();
                nonStriker = prev.getNonStriker();

                // Replace dismissed batter with next available batter
                if (prev.isWicket()) {
                    nextBatterIdx = Math.min(battingSquad.size() - 1, dismissed.size() + 1);
                    String newBatter = pickNextBatter(battingSquad, dismissed, striker, nonStriker);
                    if (prev.getBatter().equals(prev.getDismissedBatter())) {
                        striker = newBatter;
                    } else {
                        nonStriker = newBatter;
                    }
                }

                // Rotate strike on odd bat/bye/legbye runs
                int runningRuns = prev.getRunsBat() + (("B".equals(prev.getExtraType()) || "LB".equals(prev.getExtraType())) ? prev.getRunsExtra() : 0);
                if (runningRuns % 2 == 1) {
                    String tmp = striker;
                    striker = nonStriker;
                    nonStriker = tmp;
                }

                // Rotate strike at end of over (when legal ball count hits multiple of 6 and prev ball was legal)
                if (prev.isLegalBall() && currentLegalBalls > 0 && currentLegalBalls % 6 == 0) {
                    String tmp = striker;
                    striker = nonStriker;
                    nonStriker = tmp;
                }
            }

            // Pick bowler based on 1-based over number
            int overNumber = (currentLegalBalls / 6) + 1;
            String bowler = bowlingSquad.get((overNumber - 1) % bowlingSquad.size());

            // Simulate delivery outcome with realistic T20 distribution
            DeliveryOutcome outcome = rollOutcome();

            int newLegalBalls = currentLegalBalls + (outcome.legal ? 1 : 0);
            int newRuns = currentRuns + outcome.runsBat + outcome.runsExtra;
            int newWickets = currentWickets + (outcome.wicket ? 1 : 0);
            int ballInOver = outcome.legal ? (((currentLegalBalls % 6) + 1)) : ((currentLegalBalls % 6) + 1);
            String overLabel = outcome.legal
                    ? ScorecardService.formatOvers(newLegalBalls)
                    : ScorecardService.formatOvers(currentLegalBalls);

            long seq = nextSequence(matchId);

            Ball ball = new Ball();
            ball.setMatchId(matchId);
            ball.setSeq(seq);
            ball.setRound(round);
            ball.setInnings(innings);
            ball.setOver(overNumber);
            ball.setBallInOver(ballInOver);
            ball.setOverLabel(overLabel);
            ball.setBattingTeam(battingTeam);
            ball.setBowlingTeam(bowlingTeam);
            ball.setBatter(striker);
            ball.setNonStriker(nonStriker);
            ball.setBowler(bowler);
            ball.setRunsBat(outcome.runsBat);
            ball.setRunsExtra(outcome.runsExtra);
            ball.setTotalRuns(outcome.runsBat + outcome.runsExtra);
            ball.setExtraType(outcome.extraType);
            ball.setLegalBall(outcome.legal);
            ball.setWicket(outcome.wicket);
            ball.setWicketType(outcome.wicketType);
            ball.setDismissedBatter(outcome.wicket ? striker : null);
            ball.setInningsRuns(newRuns);
            ball.setInningsWickets(newWickets);
            ball.setInningsLegalBalls(newLegalBalls);
            ball.setScoreText(newRuns + "/" + newWickets);
            ball.setEventBadge(outcome.badge);
            ball.setCreatedAt(Instant.now());

            // Instant grounded commentary so the live ball broadcast is NEVER blocked!
            ball.setCommentary(commentaryService.buildTemplateCommentary(ball));
            ball.setCommentarySource("template");

            ball = ballRepository.save(ball);

            // Check if over completed or innings ended
            boolean maxWickets = newWickets >= Math.min(10, battingSquad.size() - 1);
            boolean oversFinished = newLegalBalls >= match.getOversLimit() * 6;
            boolean targetChased = innings == 2 && newRuns > inn1Runs;
            boolean inningsEnded = maxWickets || oversFinished || targetChased;
            boolean overCompleted = (outcome.legal && newLegalBalls % 6 == 0) || inningsEnded;

            // Update match metadata
            match.setLastSeq(seq);
            match.setUpdatedAt(Instant.now());

            String matchResult = null;
            if (inningsEnded) {
                if (innings == 1) {
                    match.setCurrentInnings(2);
                    match.setStatus("LIVE");
                } else {
                    if (newRuns > inn1Runs) {
                        int wicketsLeft = Math.min(10, battingSquad.size() - 1) - newWickets;
                        matchResult = match.getTeamB() + " won by " + wicketsLeft + " wicket(s)";
                    } else if (newRuns == inn1Runs) {
                        matchResult = "Match tied!";
                    } else {
                        matchResult = match.getTeamA() + " won by " + (inn1Runs - newRuns) + " run(s)";
                    }
                    match.setLastResult(matchResult);
                    // Mark COMPLETED for one tick so clients see result banner, then next tick loops seamlessly
                    match.setStatus("COMPLETED");
                }
            } else {
                match.setStatus("LIVE");
            }
            matchRepository.save(match);

            // 1. Immediately publish ball over WebSocket (sub-second fan-out!)
            try {
                Map<String, Object> wsBall = webSocketHandler.toBallMessage(ball, false);
                Scorecard liveScorecard = scorecardService.computeScorecard(match);
                wsBall.put("scorecard", liveScorecard);
                eventBus.publish(matchId, objectMapper.writeValueAsString(wsBall));
            } catch (Exception ex) {
                log.warn("Failed to publish live ball {}: {}", seq, ex.getMessage());
            }

            // 2. Async AI commentary upgrade (never blocks ball delivery!)
            commentaryService.generateAndBroadcastAsync(ball);

            // 3. Score predictions if this over just finished
            if (overCompleted) {
                int overRuns = ball.getTotalRuns();
                for (Ball b : currentInnBalls) {
                    if (b.getOver() == overNumber) {
                        overRuns += b.getTotalRuns();
                    }
                }
                predictionService.scoreCompletedOver(matchId, round, innings, overNumber, overRuns);
            }

            // 4. G2: Trigger async innings summary with 3 highlights when innings ends
            if (inningsEnded) {
                List<Ball> completedInnBalls = new ArrayList<>(currentInnBalls);
                completedInnBalls.add(ball);
                inningsSummaryService.generateAndBroadcast(match, innings, completedInnBalls);
            }

            // 5. Prune very old archived balls on forever-looping demo so MongoDB stays fast & bounded
            if (seq > maxRetainedBalls && seq % 25 == 0) {
                ballRepository.deleteByMatchIdAndSeqLessThan(matchId, seq - maxRetainedBalls);
            }

            return ball;
        }
    }

    private void startNewRound(Match match, String previousResult) {
        int nextRound = match.getCurrentRound() + 1;
        match.setCurrentRound(nextRound);
        match.setCurrentInnings(1);
        match.setRoundStartSeq(match.getLastSeq());
        match.setStatus("LIVE");
        match.setLastResult(previousResult);
        match.setUpdatedAt(Instant.now());
        matchRepository.save(match);

        try {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "match_round");
            event.put("matchId", match.getId());
            event.put("round", nextRound);
            event.put("previousResult", previousResult);
            event.put("lastSeq", match.getLastSeq());
            eventBus.publish(match.getId(), objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            log.warn("Failed to publish match_round event: {}", ex.getMessage());
        }
    }

    private long nextSequence(String matchId) {
        Query query = Query.query(Criteria.where("_id").is("match_seq:" + matchId));
        Update update = new Update().inc("seq", 1L);
        FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true).upsert(true);
        Counter counter = mongoTemplate.findAndModify(query, update, options, Counter.class);
        return counter != null ? counter.getSeq() : 1L;
    }

    private String pickNextBatter(List<String> squad, Set<String> dismissed, String striker, String nonStriker) {
        for (String p : squad) {
            if (!dismissed.contains(p) && !p.equals(striker) && !p.equals(nonStriker)) {
                return p;
            }
        }
        return squad.get(squad.size() - 1);
    }

    private DeliveryOutcome rollOutcome() {
        int r = random.nextInt(100);
        if (r < 20) return new DeliveryOutcome(0, 0, null, true, false, null, "0");
        if (r < 48) return new DeliveryOutcome(1, 0, null, true, false, null, "1");
        if (r < 62) return new DeliveryOutcome(2, 0, null, true, false, null, "2");
        if (r < 65) return new DeliveryOutcome(3, 0, null, true, false, null, "3");
        if (r < 79) return new DeliveryOutcome(4, 0, null, true, false, null, "4");
        if (r < 87) return new DeliveryOutcome(6, 0, null, true, false, null, "6");
        if (r < 93) {
            String wType = WICKET_TYPES.get(random.nextInt(WICKET_TYPES.size()));
            return new DeliveryOutcome(0, 0, null, true, true, wType, "W");
        }
        if (r < 96) return new DeliveryOutcome(0, 1, "WD", false, false, null, "WD");
        if (r < 98) return new DeliveryOutcome(random.nextBoolean() ? 1 : 0, 1, "NB", false, false, null, "NB");
        return new DeliveryOutcome(0, 1, "LB", true, false, null, "LB");
    }

    private record DeliveryOutcome(
            int runsBat,
            int runsExtra,
            String extraType,
            boolean legal,
            boolean wicket,
            String wicketType,
            String badge
    ) {}
}
