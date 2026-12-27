package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.dto.ScorecardDto.BatterStat;
import com.krikbuzz.live.dto.ScorecardDto.BowlerStat;
import com.krikbuzz.live.dto.ScorecardDto.InningsScore;
import com.krikbuzz.live.dto.ScorecardDto.OverSummary;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.InningsSummary;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.repository.InningsSummaryRepository;
import com.krikbuzz.live.ws.MatchEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * G2: Generates an AI innings summary with EXACTLY 3 grounded highlights when an innings ends.
 */
@Service
public class InningsSummaryService {

    private static final Logger log = LoggerFactory.getLogger(InningsSummaryService.class);

    private static final String SYSTEM_PROMPT = """
            You are a cricket match analyst. Given the exact innings scorecard JSON, write EXACTLY 3 short bullet highlights (one per line, no numbering, no markdown symbols, max 20 words each).
            Use ONLY numbers and names present in the JSON. Never invent anything.
            """;

    private final ScorecardService scorecardService;
    private final InningsSummaryRepository summaryRepository;
    private final AiClientService aiClient;
    private final MatchEventBus eventBus;
    private final ObjectMapper objectMapper;

    public InningsSummaryService(
            ScorecardService scorecardService,
            InningsSummaryRepository summaryRepository,
            AiClientService aiClient,
            MatchEventBus eventBus,
            ObjectMapper objectMapper
    ) {
        this.scorecardService = scorecardService;
        this.summaryRepository = summaryRepository;
        this.aiClient = aiClient;
        this.eventBus = eventBus;
        this.objectMapper = objectMapper;
    }

    @Async("aiExecutor")
    public void generateAndBroadcast(Match match, int inningsNum, List<Ball> inningsBalls) {
        try {
            if (summaryRepository.findByMatchIdAndRoundAndInnings(match.getId(), match.getCurrentRound(), inningsNum).isPresent()) {
                return;
            }
            String battingTeam = inningsNum == 1 ? match.getTeamA() : match.getTeamB();
            String bowlingTeam = inningsNum == 1 ? match.getTeamB() : match.getTeamA();
            InningsScore score = scorecardService.computeInnings(inningsNum, battingTeam, bowlingTeam, inningsBalls);

            List<String> highlights = buildDeterministicHighlights(score);
            String source = "template";

            if (aiClient.isLlmAvailable()) {
                String json = objectMapper.writeValueAsString(score);
                Optional<String> llm = aiClient.complete(SYSTEM_PROMPT, "Innings scorecard: " + json, 180);
                if (llm.isPresent()) {
                    List<String> parsed = Arrays.stream(llm.get().split("\\r?\\n"))
                            .map(line -> line.replaceFirst("^[-*•\\d.)\\s]+", "").trim())
                            .filter(line -> line.length() > 10)
                            .limit(3)
                            .toList();
                    if (parsed.size() == 3) {
                        highlights = parsed;
                        source = "ai";
                    }
                }
            }

            InningsSummary summary = new InningsSummary();
            summary.setMatchId(match.getId());
            summary.setRound(match.getCurrentRound());
            summary.setInnings(inningsNum);
            summary.setBattingTeam(battingTeam);
            summary.setBowlingTeam(bowlingTeam);
            summary.setRuns(score.runs());
            summary.setWickets(score.wickets());
            summary.setOvers(score.overs());
            summary.setHighlights(highlights);
            summary.setSource(source);
            summary.setCreatedAt(Instant.now());
            summary = summaryRepository.save(summary);

            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "innings_summary");
            event.put("matchId", match.getId());
            event.put("summary", summary);
            eventBus.publish(match.getId(), objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            log.warn("Failed to generate innings summary for match {} innings {}: {}", match.getId(), inningsNum, ex.getMessage());
        }
    }

    public List<String> buildDeterministicHighlights(InningsScore score) {
        List<String> highlights = new ArrayList<>();

        // Highlight 1: Overall innings score & run rate
        highlights.add(score.battingTeam() + " finished on " + score.runs() + "/" + score.wickets()
                + " in " + score.overs() + " overs (RR " + score.runRate() + ").");

        // Highlight 2: Top batter or total boundaries
        score.batters().stream()
                .max(Comparator.comparingInt(BatterStat::runs).thenComparingInt(b -> -b.balls()))
                .ifPresentOrElse(
                        b -> highlights.add(b.name() + " top-scored with " + b.runs() + " off " + b.balls()
                                + " balls (" + b.fours() + " fours, " + b.sixes() + " sixes)."),
                        () -> highlights.add("No batting scores recorded in this innings.")
                );

        // Highlight 3: Best bowler or biggest over
        Optional<BowlerStat> topBowler = score.bowlers().stream()
                .max(Comparator.comparingInt(BowlerStat::wickets).thenComparingDouble(b -> -b.economy()));
        Optional<OverSummary> bigOver = score.overSummaries().stream()
                .max(Comparator.comparingInt(OverSummary::runs));

        if (topBowler.isPresent() && topBowler.get().wickets() > 0) {
            BowlerStat bw = topBowler.get();
            highlights.add(bw.name() + " led the " + score.bowlingTeam() + " attack with "
                    + bw.wickets() + "/" + bw.runs() + " in " + bw.overs() + " overs.");
        } else if (bigOver.isPresent()) {
            OverSummary ov = bigOver.get();
            highlights.add("Biggest over was over " + ov.over() + ", producing " + ov.runs() + " runs.");
        } else {
            highlights.add("Extras contributed " + score.extras().total() + " runs to the total.");
        }

        return highlights;
    }

    public List<InningsSummary> getSummaries(String matchId, int round) {
        return summaryRepository.findByMatchIdAndRoundOrderByInningsAsc(matchId, round);
    }
}
