package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.dto.MatchDtos.AskResponse;
import com.krikbuzz.live.dto.ScorecardDto.BatterStat;
import com.krikbuzz.live.dto.ScorecardDto.BowlerStat;
import com.krikbuzz.live.dto.ScorecardDto.InningsScore;
import com.krikbuzz.live.dto.ScorecardDto.OverSummary;
import com.krikbuzz.live.dto.ScorecardDto.Scorecard;
import com.krikbuzz.live.exception.ApiException;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.MatchRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Grounded "Ask the match" Q&A service.
 * Anti-hallucination architecture (3 layers):
 * 1. Fact-sheet grounding: EVERY stat (runs, wickets, overs, strike rate, economy, top scorer,
 *    best bowler, boundaries, extras) is computed deterministically from MongoDB ball documents.
 * 2. Out-of-scope refusal: Questions about unavailable data (weather, pitch temp, umpires, career
 *    stats, future outcomes, net worth, etc.) are explicitly refused.
 * 3. Post-generation numeric verifier: Every number in an LLM response is verified against the
 *    serialized JSON fact sheet (plus numbers appearing in the user's question). If ANY number is
 *    ungrounded/invented, we reject the LLM text and return the deterministic DB answer instead!
 */
@Service
public class AskMatchService {

    private static final String REFUSAL =
            "I can only answer using recorded match data, and the stored match data does not contain that information.";

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");

    private static final List<String> OUT_OF_SCOPE_KEYWORDS = List.of(
            "weather", "rain", "temperature", "humidity", "wind", "pitch report",
            "umpire", "referee", "stadium capacity", "crowd", "attendance", "ticket",
            "wife", "girlfriend", "salary", "net worth", "age", "birthday", "height",
            "career", "world cup history", "all time", "all-time", "who will win",
            "predict", "next ball", "tomorrow", "yesterday", "coach", "commentator",
            "broadcast", "channel", "tv", "president", "capital", "recipe", "joke"
    );

    private static final String SYSTEM_PROMPT = """
            You are Krikbuzz Live's match analyst.
            Answer the user's question in 1-2 crisp sentences using ONLY the exact numbers and facts in the JSON fact sheet provided.
            STRICT RULES:
            - Never invent, estimate, extrapolate, or recall any number or fact not present in the fact sheet.
            - If the fact sheet does not contain the information needed to answer, respond EXACTLY with:
              "I can only answer using recorded match data, and the stored match data does not contain that information."
            - Copy numbers verbatim from the fact sheet.
            """;

    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final ScorecardService scorecardService;
    private final AiClientService aiClient;
    private final ObjectMapper objectMapper;

    public AskMatchService(
            MatchRepository matchRepository,
            BallRepository ballRepository,
            ScorecardService scorecardService,
            AiClientService aiClient,
            ObjectMapper objectMapper
    ) {
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.scorecardService = scorecardService;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    public AskResponse ask(String matchId, String questionRaw) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));

        String question = questionRaw == null ? "" : questionRaw.trim();
        if (question.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Question cannot be empty");
        }

        List<Ball> balls = ballRepository.findByMatchIdAndRoundOrderBySeqAsc(matchId, match.getCurrentRound());
        Scorecard sc = scorecardService.computeFromBalls(match, balls);

        // Layer 1: Deterministic refusal for clearly out-of-scope questions
        if (isOutOfScope(question)) {
            return new AskResponse(REFUSAL, false, "guardrail", List.of("out-of-scope filter"));
        }

        if (balls.isEmpty()) {
            return new AskResponse(
                    "No balls have been bowled in the current round of " + match.getTitle() + " yet.",
                    true,
                    "database",
                    List.of("round=" + match.getCurrentRound(), "balls=0")
            );
        }

        Map<String, Object> factSheet = buildFactSheet(match, sc, balls);
        AskResponse deterministic = answerDeterministically(match, sc, balls, question);

        // Layer 2: If LLM is available and the question is in-scope, let it compose a natural answer
        // strictly from the factSheet, then run Layer 3 numeric grounding verification.
        if (aiClient.isLlmAvailable()) {
            try {
                String factJson = objectMapper.writeValueAsString(factSheet);
                String userPrompt = "Fact sheet JSON:\n" + factJson + "\n\nQuestion: " + question;
                Optional<String> llmReply = aiClient.complete(SYSTEM_PROMPT, userPrompt, 140);
                if (llmReply.isPresent()) {
                    String candidate = llmReply.get().trim();
                    if (isRefusal(candidate)) {
                        return new AskResponse(REFUSAL, false, aiClient.getActiveProvider(), List.of("llm-refusal"));
                    }
                    if (verifyNumbersGrounded(candidate, factJson, question)) {
                        return new AskResponse(
                                candidate,
                                true,
                                aiClient.getActiveProvider(),
                                List.of("round=" + match.getCurrentRound(), "balls=" + balls.size(), "verified-numbers")
                        );
                    }
                    // If LLM hallucinated a number, fall back safely to our 100%-DB deterministic answer!
                }
            } catch (Exception ignored) {
                // Fall back to deterministic answer below
            }
        }

        return deterministic;
    }

    public boolean verifyNumbersGrounded(String answer, String factJson, String question) {
        Set<String> allowed = new HashSet<>();
        extractNormalizedNumbers(factJson, allowed);
        extractNormalizedNumbers(question, allowed);
        // Allow small structural numbers used in natural language like "1st"/"2nd" innings counts (1, 2)
        allowed.add("1");
        allowed.add("2");

        Matcher m = NUMBER_PATTERN.matcher(answer);
        while (m.find()) {
            String token = normalizeNumber(m.group());
            if (!allowed.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private void extractNormalizedNumbers(String text, Set<String> target) {
        Matcher m = NUMBER_PATTERN.matcher(text);
        while (m.find()) {
            target.add(normalizeNumber(m.group()));
        }
    }

    private String normalizeNumber(String raw) {
        if (raw.contains(".")) {
            try {
                double d = Double.parseDouble(raw);
                if (d == Math.rint(d)) {
                    return String.valueOf((long) d);
                }
                return String.valueOf(d);
            } catch (NumberFormatException ignored) {
                return raw;
            }
        }
        try {
            return String.valueOf(Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            return raw;
        }
    }

    private boolean isOutOfScope(String question) {
        String q = question.toLowerCase(Locale.ROOT);
        for (String kw : OUT_OF_SCOPE_KEYWORDS) {
            if (q.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private boolean isRefusal(String reply) {
        String lower = reply.toLowerCase(Locale.ROOT);
        return lower.contains("does not contain that information")
                || lower.contains("don't have that information")
                || lower.contains("cannot be answered from")
                || lower.contains("not in the match data");
    }

    private Map<String, Object> buildFactSheet(Match match, Scorecard sc, List<Ball> balls) {
        Map<String, Object> fs = new LinkedHashMap<>();
        fs.put("matchId", match.getId());
        fs.put("title", match.getTitle());
        fs.put("series", match.getSeries());
        fs.put("venue", match.getVenue());
        fs.put("teamA", match.getTeamA());
        fs.put("teamB", match.getTeamB());
        fs.put("oversLimit", match.getOversLimit());
        fs.put("status", match.getStatus());
        fs.put("result", match.getLastResult());
        fs.put("currentInnings", sc.currentInnings());
        fs.put("target", sc.target());
        fs.put("runsNeeded", sc.runsNeeded());
        fs.put("ballsRemaining", sc.ballsRemaining());
        fs.put("requiredRunRate", sc.requiredRunRate());
        fs.put("activeStriker", sc.activeStriker());
        fs.put("activeNonStriker", sc.activeNonStriker());
        fs.put("activeBowler", sc.activeBowler());
        fs.put("innings", sc.inningsScores());

        List<BatterStat> allBatters = new ArrayList<>();
        List<BowlerStat> allBowlers = new ArrayList<>();
        int totalFours = 0;
        int totalSixes = 0;
        for (InningsScore inn : sc.inningsScores()) {
            allBatters.addAll(inn.batters());
            allBowlers.addAll(inn.bowlers());
            for (BatterStat b : inn.batters()) {
                totalFours += b.fours();
                totalSixes += b.sixes();
            }
        }
        allBatters.stream()
                .max(Comparator.comparingInt(BatterStat::runs).thenComparingInt(b -> -b.balls()))
                .ifPresent(b -> fs.put("topScorer", b));
        allBowlers.stream()
                .max(Comparator.comparingInt(BowlerStat::wickets).thenComparingDouble(b -> -b.economy()))
                .ifPresent(b -> fs.put("topWicketTaker", b));
        fs.put("totalFours", totalFours);
        fs.put("totalSixes", totalSixes);
        Ball last = balls.get(balls.size() - 1);
        fs.put("lastBall", Map.of(
                "over", last.getOverLabel(),
                "batter", last.getBatter(),
                "bowler", last.getBowler(),
                "runs", last.getTotalRuns(),
                "wicket", last.isWicket(),
                "event", last.getEventBadge(),
                "score", last.getScoreText()
        ));
        return fs;
    }

    public AskResponse answerDeterministically(Match match, Scorecard sc, List<Ball> balls, String question) {
        String q = question.toLowerCase(Locale.ROOT);
        InningsScore current = sc.currentInningsScore();

        List<BatterStat> allBatters = new ArrayList<>();
        List<BowlerStat> allBowlers = new ArrayList<>();
        List<OverSummary> allOvers = new ArrayList<>();
        for (InningsScore inn : sc.inningsScores()) {
            allBatters.addAll(inn.batters());
            allBowlers.addAll(inn.bowlers());
            allOvers.addAll(inn.overSummaries());
        }

        // 1. Check specific player name mention
        for (BatterStat b : allBatters) {
            String full = b.name().toLowerCase(Locale.ROOT);
            String lastName = full.substring(full.lastIndexOf(' ') + 1);
            if (q.contains(full) || (lastName.length() > 3 && q.contains(lastName) && !q.contains("top") && !q.contains("who"))) {
                String status = b.out() ? ("out (" + b.dismissal() + ")") : "not out";
                return new AskResponse(
                        b.name() + " has scored " + b.runs() + " runs off " + b.balls() + " balls ("
                                + b.fours() + " fours, " + b.sixes() + " sixes, SR " + b.strikeRate() + ") — " + status + ".",
                        true,
                        "database",
                        List.of("batter=" + b.name(), "round=" + match.getCurrentRound())
                );
            }
        }
        for (BowlerStat bw : allBowlers) {
            String full = bw.name().toLowerCase(Locale.ROOT);
            String lastName = full.substring(full.lastIndexOf(' ') + 1);
            if (q.contains(full) || (lastName.length() > 3 && q.contains(lastName) && !q.contains("who"))) {
                return new AskResponse(
                        bw.name() + " has bowled " + bw.overs() + " overs, taking " + bw.wickets()
                                + " wicket(s) for " + bw.runs() + " runs (economy " + bw.economy() + ").",
                        true,
                        "database",
                        List.of("bowler=" + bw.name(), "round=" + match.getCurrentRound())
                );
            }
        }

        // 2. Top scorer / highest runs / most runs
        if (q.contains("top scorer") || q.contains("highest scorer") || q.contains("most runs")
                || q.contains("leading scorer") || q.contains("best batter") || q.contains("best batsman")) {
            Optional<BatterStat> top = allBatters.stream()
                    .max(Comparator.comparingInt(BatterStat::runs).thenComparingInt(b -> -b.balls()));
            if (top.isPresent()) {
                BatterStat b = top.get();
                return new AskResponse(
                        b.name() + " is the top scorer so far with " + b.runs() + " runs off " + b.balls()
                                + " balls (" + b.fours() + " fours, " + b.sixes() + " sixes, SR " + b.strikeRate() + ").",
                        true,
                        "database",
                        List.of("topScorer=" + b.name(), "runs=" + b.runs())
                );
            }
        }

        // 3. Top wicket-taker / best bowler
        if (q.contains("most wickets") || q.contains("top wicket") || q.contains("best bowler")
                || q.contains("leading wicket") || q.contains("highest wicket")) {
            Optional<BowlerStat> top = allBowlers.stream()
                    .max(Comparator.comparingInt(BowlerStat::wickets).thenComparingDouble(b -> -b.economy()));
            if (top.isPresent()) {
                BowlerStat bw = top.get();
                return new AskResponse(
                        bw.name() + " leads the bowling with " + bw.wickets() + " wicket(s) for "
                                + bw.runs() + " runs in " + bw.overs() + " overs (economy " + bw.economy() + ").",
                        true,
                        "database",
                        List.of("topBowler=" + bw.name(), "wickets=" + bw.wickets())
                );
            }
        }

        // 4. Target / required run rate / need to win
        if (q.contains("target") || q.contains("need") || q.contains("required") || q.contains("chase") || q.contains("rrr")) {
            if (sc.target() != null) {
                return new AskResponse(
                        current.battingTeam() + " need " + sc.runsNeeded() + " runs from " + sc.ballsRemaining()
                                + " balls to reach the target of " + sc.target() + " (required run rate " + sc.requiredRunRate() + ").",
                        true,
                        "database",
                        List.of("target=" + sc.target(), "runsNeeded=" + sc.runsNeeded())
                );
            }
            return new AskResponse(
                    "This is the first innings — no target has been set yet. "
                            + current.battingTeam() + " are " + current.runs() + "/" + current.wickets()
                            + " in " + current.overs() + " overs.",
                    true,
                    "database",
                    List.of("innings=1")
            );
        }

        // 5. Run rate
        if (q.contains("run rate") || q.contains("crr")) {
            String extra = sc.requiredRunRate() != null ? (" Required run rate is " + sc.requiredRunRate() + ".") : "";
            return new AskResponse(
                    current.battingTeam() + "'s current run rate is " + current.runRate()
                            + " (" + current.runs() + "/" + current.wickets() + " in " + current.overs() + " overs)." + extra,
                    true,
                    "database",
                    List.of("crr=" + current.runRate())
            );
        }

        // 6. Boundaries (sixes / fours)
        if (q.contains("six") || q.contains("6s") || q.contains("four") || q.contains("4s") || q.contains("boundar")) {
            int fours = allBatters.stream().mapToInt(BatterStat::fours).sum();
            int sixes = allBatters.stream().mapToInt(BatterStat::sixes).sum();
            return new AskResponse(
                    "So far in this match there have been " + fours + " four(s) and " + sixes + " six(es) across all innings.",
                    true,
                    "database",
                    List.of("fours=" + fours, "sixes=" + sixes)
            );
        }

        // 7. Extras
        if (q.contains("extra") || q.contains("wide") || q.contains("no ball") || q.contains("bye")) {
            var ex = current.extras();
            return new AskResponse(
                    current.battingTeam() + " have received " + ex.total() + " extra(s) this innings: "
                            + ex.wides() + " wide(s), " + ex.noBalls() + " no-ball(s), "
                            + ex.byes() + " bye(s), " + ex.legByes() + " leg-bye(s).",
                    true,
                    "database",
                    List.of("extras=" + ex.total())
            );
        }

        // 8. Highest over / last over
        if (q.contains("biggest over") || q.contains("highest over") || q.contains("most expensive over")) {
            Optional<OverSummary> max = allOvers.stream().max(Comparator.comparingInt(OverSummary::runs));
            if (max.isPresent()) {
                OverSummary ov = max.get();
                return new AskResponse(
                        "The highest-scoring over so far is innings " + ov.innings() + ", over " + ov.over()
                                + " with " + ov.runs() + " runs and " + ov.wickets() + " wicket(s).",
                        true,
                        "database",
                        List.of("innings=" + ov.innings(), "over=" + ov.over(), "runs=" + ov.runs())
                );
            }
        }

        // 9. Last ball / latest delivery
        if (q.contains("last ball") || q.contains("latest") || q.contains("recent")) {
            Ball last = balls.get(balls.size() - 1);
            return new AskResponse(
                    "Last ball (" + last.getOverLabel() + "): " + last.getCommentary(),
                    true,
                    "database",
                    List.of("seq=" + last.getSeq())
            );
        }

        // 10. Current score / who is batting / bowling / match status
        if (q.contains("score") || q.contains("status") || q.contains("batting") || q.contains("bowling")
                || q.contains("wicket") || q.contains("over") || q.contains("crease") || q.contains("result") || q.contains("who won")) {
            String targetPart = sc.target() != null
                    ? " Target: " + sc.target() + " (need " + sc.runsNeeded() + " off " + sc.ballsRemaining() + " balls)."
                    : "";
            return new AskResponse(
                    current.battingTeam() + " are " + current.runs() + "/" + current.wickets()
                            + " in " + current.overs() + " overs (RR " + current.runRate() + "). "
                            + "At the crease: " + sc.activeStriker() + " and " + sc.activeNonStriker()
                            + "; bowling: " + sc.activeBowler() + "." + targetPart,
                    true,
                    "database",
                    List.of("score=" + current.runs() + "/" + current.wickets(), "overs=" + current.overs())
            );
        }

        // Safe refusal for anything else that isn't clearly supported by our match data
        return new AskResponse(REFUSAL, false, "guardrail", List.of("unmatched-query"));
    }
}
