package com.krikbuzz.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.ws.MatchEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Generates ONE line of grounded commentary per ball asynchronously so the live ball
 * feed is NEVER blocked waiting for an LLM response.
 */
@Service
public class CommentaryService {

    private static final Logger log = LoggerFactory.getLogger(CommentaryService.class);

    private static final String SYSTEM_PROMPT = """
            You are a lively cricket commentator. Write EXACTLY ONE short punchy commentary sentence (max 22 words)
            describing the delivery strictly from the provided JSON ball data.
            Rules:
            - Do NOT invent any fielding position, shot speed, stadium crowd size, or stat not in the JSON.
            - Use exact player names and exact runs/score from the JSON.
            - No quotes, no hashtags, no emojis.
            """;

    private final AiClientService aiClient;
    private final BallRepository ballRepository;
    private final MatchEventBus eventBus;
    private final ObjectMapper objectMapper;

    public CommentaryService(
            AiClientService aiClient,
            BallRepository ballRepository,
            MatchEventBus eventBus,
            ObjectMapper objectMapper
    ) {
        this.aiClient = aiClient;
        this.ballRepository = ballRepository;
        this.eventBus = eventBus;
        this.objectMapper = objectMapper;
    }

    /**
     * Generates an instant deterministic grounded line to attach immediately when the ball is broadcast.
     */
    public String buildTemplateCommentary(Ball ball) {
        int variant = (int) (Math.abs(ball.getSeq()) % 3);
        String b = ball.getBatter();
        String bw = ball.getBowler();
        String score = ball.getScoreText();
        String over = ball.getOverLabel();

        if (ball.isWicket()) {
            String type = ball.getWicketType() != null ? ball.getWicketType().toLowerCase() : "out";
            return switch (variant) {
                case 0 -> over + " " + bw + " strikes! " + b + " is dismissed (" + type + "), score " + score + ".";
                case 1 -> "WICKET! " + bw + " removes " + b + " (" + type + ") at " + score + ".";
                default -> "Big breakthrough! " + b + " walks back (" + type + ") off " + bw + ". " + ball.getBattingTeam() + " " + score + ".";
            };
        }

        if ("WD".equals(ball.getExtraType())) {
            return over + " " + bw + " bowls a wide, " + ball.getTotalRuns() + " extra run(s) added. Score " + score + ".";
        }
        if ("NB".equals(ball.getExtraType())) {
            return over + " No ball from " + bw + "! " + ball.getTotalRuns() + " total run(s) off the delivery, score " + score + ".";
        }
        if ("LB".equals(ball.getExtraType()) || "B".equals(ball.getExtraType())) {
            String label = "LB".equals(ball.getExtraType()) ? "leg bye" : "bye";
            return over + " " + ball.getTotalRuns() + " " + label + "(s) taken against " + bw + ". Score " + score + ".";
        }

        return switch (ball.getRunsBat()) {
            case 6 -> switch (variant) {
                case 0 -> over + " SIX! " + b + " launches " + bw + " all the way! Score " + score + ".";
                case 1 -> "Massive hit! " + b + " takes " + bw + " for 6 runs. " + ball.getBattingTeam() + " " + score + ".";
                default -> over + " Clean strike from " + b + ", 6 runs off " + bw + "! Score " + score + ".";
            };
            case 4 -> switch (variant) {
                case 0 -> over + " FOUR! " + b + " dispatches " + bw + " to the boundary. Score " + score + ".";
                case 1 -> "Crisp boundary! " + b + " collects 4 runs off " + bw + ". " + ball.getBattingTeam() + " " + score + ".";
                default -> over + " " + b + " finds the gap against " + bw + " for FOUR. Score " + score + ".";
            };
            case 3 -> over + " " + b + " and " + ball.getNonStriker() + " hustle back for 3 runs off " + bw + ". Score " + score + ".";
            case 2 -> over + " Good running! " + b + " picks up 2 runs off " + bw + ". Score " + score + ".";
            case 1 -> switch (variant) {
                case 0 -> over + " " + b + " rotates strike with a single off " + bw + ". Score " + score + ".";
                case 1 -> over + " Easy single for " + b + " facing " + bw + ". " + ball.getBattingTeam() + " " + score + ".";
                default -> over + " 1 run to " + b + " off " + bw + ", score moves to " + score + ".";
            };
            default -> switch (variant) {
                case 0 -> over + " Dot ball! " + bw + " keeps " + b + " quiet at " + score + ".";
                case 1 -> over + " Tight delivery from " + bw + ", no run for " + b + ". Score " + score + ".";
                default -> over + " " + b + " defends safely off " + bw + ", score stays " + score + ".";
            };
        };
    }

    /**
     * Asynchronously upgrades ball commentary via LLM (when configured) and pushes a
     * `ball_commentary` WebSocket event. Never blocks ball persistence or live fan-out.
     */
    @Async("aiExecutor")
    public void generateAndBroadcastAsync(Ball ball) {
        if (!aiClient.isLlmAvailable()) {
            return;
        }
        try {
            Map<String, Object> facts = new LinkedHashMap<>();
            facts.put("over", ball.getOverLabel());
            facts.put("battingTeam", ball.getBattingTeam());
            facts.put("batter", ball.getBatter());
            facts.put("bowler", ball.getBowler());
            facts.put("runsBat", ball.getRunsBat());
            facts.put("runsExtra", ball.getRunsExtra());
            facts.put("extraType", ball.getExtraType());
            facts.put("totalRuns", ball.getTotalRuns());
            facts.put("wicket", ball.isWicket());
            facts.put("wicketType", ball.getWicketType());
            facts.put("scoreAfterBall", ball.getScoreText());

            String userPrompt = "Ball JSON: " + objectMapper.writeValueAsString(facts);
            Optional<String> aiLine = aiClient.complete(SYSTEM_PROMPT, userPrompt, 120);
            if (aiLine.isEmpty()) {
                return;
            }

            String cleaned = aiLine.get().replaceAll("\\s+", " ").replaceAll("^\"|\"$", "").trim();
            if (cleaned.length() < 8 || cleaned.length() > 220) {
                return;
            }

            ball.setCommentary(cleaned);
            ball.setCommentarySource("ai");
            ballRepository.save(ball);

            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "ball_commentary");
            event.put("matchId", ball.getMatchId());
            event.put("seq", ball.getSeq());
            event.put("commentary", cleaned);
            event.put("source", "ai");
            eventBus.publish(ball.getMatchId(), objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            log.debug("Async commentary skipped for seq {}: {}", ball.getSeq(), ex.getMessage());
        }
    }
}
