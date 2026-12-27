package com.krikbuzz.live;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.dto.MatchDtos.AskResponse;
import com.krikbuzz.live.dto.ScorecardDto.Scorecard;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.service.AskMatchService;
import com.krikbuzz.live.service.ScorecardService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AskMatchGroundingTest {

    private final ScorecardService scorecardService = new ScorecardService(null);
    private final AskMatchService askService = new AskMatchService(null, null, scorecardService, null, new ObjectMapper());

    private Match sampleMatch() {
        Match m = new Match();
        m.setId("demo");
        m.setTitle("India vs Australia");
        m.setTeamA("India");
        m.setTeamB("Australia");
        m.setOversLimit(5);
        m.setCurrentRound(1);
        m.setCurrentInnings(1);
        m.setStatus("LIVE");
        return m;
    }

    private Ball makeBall(long seq, String batter, String bowler, int runsBat, boolean wicket) {
        Ball b = new Ball();
        b.setMatchId("demo");
        b.setRound(1);
        b.setInnings(1);
        b.setOver(1);
        b.setSeq(seq);
        b.setOverLabel("0." + seq);
        b.setBattingTeam("India");
        b.setBowlingTeam("Australia");
        b.setBatter(batter);
        b.setNonStriker("Rohit Sharma");
        b.setBowler(bowler);
        b.setRunsBat(runsBat);
        b.setTotalRuns(runsBat);
        b.setLegalBall(true);
        b.setWicket(wicket);
        b.setWicketType(wicket ? "CAUGHT" : null);
        b.setDismissedBatter(wicket ? batter : null);
        b.setEventBadge(wicket ? "W" : String.valueOf(runsBat));
        return b;
    }

    @Test
    void answersTopScorerFromExactMatchData() {
        List<Ball> balls = List.of(
                makeBall(1, "Virat Kohli", "Mitchell Starc", 6, false),
                makeBall(2, "Virat Kohli", "Mitchell Starc", 4, false),
                makeBall(3, "Rohit Sharma", "Mitchell Starc", 2, false)
        );
        Match m = sampleMatch();
        Scorecard sc = scorecardService.computeFromBalls(m, balls);

        AskResponse res = askService.answerDeterministically(m, sc, balls, "Who is the top scorer?");
        assertTrue(res.grounded());
        assertTrue(res.answer().contains("Virat Kohli"));
        assertTrue(res.answer().contains("10"));
    }

    @Test
    void refusesHallucinatedNumbersInVerifier() {
        String factJson = "{\"topScorer\":{\"name\":\"Virat Kohli\",\"runs\":28,\"balls\":12}}";
        assertTrue(askService.verifyNumbersGrounded("Virat Kohli has scored 28 runs off 12 balls.", factJson, "top scorer?"));
        assertFalse(askService.verifyNumbersGrounded("Virat Kohli has scored 99 runs off 12 balls.", factJson, "top scorer?"));
    }

    @Test
    void refusesUnanswerableQuestion() {
        List<Ball> balls = List.of(makeBall(1, "Virat Kohli", "Mitchell Starc", 4, false));
        Match m = sampleMatch();
        Scorecard sc = scorecardService.computeFromBalls(m, balls);

        AskResponse res = askService.answerDeterministically(m, sc, balls, "What is the capital of France?");
        assertFalse(res.grounded());
    }
}
