package com.krikbuzz.live;

import com.krikbuzz.live.dto.ScorecardDto.Scorecard;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.service.ScorecardService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScorecardServiceTest {

    private final ScorecardService scorecardService = new ScorecardService(null);

    private Match sampleMatch() {
        Match m = new Match();
        m.setId("demo");
        m.setTeamA("India");
        m.setTeamB("Australia");
        m.setTeamAPlayers(List.of("Rohit Sharma", "Virat Kohli", "Suryakumar Yadav"));
        m.setTeamBPlayers(List.of("Mitchell Starc", "Pat Cummins"));
        m.setOversLimit(5);
        m.setCurrentRound(1);
        m.setCurrentInnings(1);
        m.setStatus("LIVE");
        return m;
    }

    private Ball makeBall(long seq, int over, int runsBat, int runsExtra, String extraType, boolean legal, boolean wicket, String wType) {
        Ball b = new Ball();
        b.setMatchId("demo");
        b.setRound(1);
        b.setInnings(1);
        b.setSeq(seq);
        b.setOver(over);
        b.setBatter("Rohit Sharma");
        b.setNonStriker("Virat Kohli");
        b.setBowler("Mitchell Starc");
        b.setRunsBat(runsBat);
        b.setRunsExtra(runsExtra);
        b.setTotalRuns(runsBat + runsExtra);
        b.setExtraType(extraType);
        b.setLegalBall(legal);
        b.setWicket(wicket);
        b.setWicketType(wType);
        b.setDismissedBatter(wicket ? "Rohit Sharma" : null);
        b.setEventBadge(wicket ? "W" : (extraType != null ? extraType : String.valueOf(runsBat)));
        return b;
    }

    @Test
    void computesLegalOversRunsWicketsAndRunRateAccurately() {
        List<Ball> balls = List.of(
                makeBall(1, 1, 4, 0, null, true, false, null),
                makeBall(2, 1, 0, 1, "WD", false, false, null), // Wide does NOT count as legal ball or ball faced
                makeBall(3, 1, 6, 0, null, true, false, null),
                makeBall(4, 1, 0, 1, "LB", true, false, null),  // Leg bye counts as legal ball, NOT charged to bowler
                makeBall(5, 1, 0, 0, null, true, true, "BOWLED")
        );

        Scorecard sc = scorecardService.computeFromBalls(sampleMatch(), balls);
        var inn = sc.currentInningsScore();

        assertEquals(12, inn.runs());
        assertEquals(1, inn.wickets());
        assertEquals(4, inn.legalBalls());
        assertEquals("0.4", inn.overs());
        assertEquals(18.0, inn.runRate()); // 12 runs in 4 legal balls -> 12*6/4 = 18.0
        assertEquals(2, inn.extras().total());
        assertEquals(1, inn.extras().wides());
        assertEquals(1, inn.extras().legByes());

        var rohit = inn.batters().stream().filter(b -> b.name().equals("Rohit Sharma")).findFirst().orElseThrow();
        assertEquals(10, rohit.runs());
        assertEquals(4, rohit.balls()); // wide excluded!
        assertEquals(1, rohit.fours());
        assertEquals(1, rohit.sixes());
        assertTrue(rohit.out());

        var starc = inn.bowlers().stream().filter(b -> b.name().equals("Mitchell Starc")).findFirst().orElseThrow();
        assertEquals(11, starc.runs()); // leg-bye excluded from bowler runs
        assertEquals(1, starc.wickets());
        assertEquals("0.4", starc.overs());
    }

    @Test
    void formatsOversCorrectly() {
        assertEquals("0.0", ScorecardService.formatOvers(0));
        assertEquals("0.5", ScorecardService.formatOvers(5));
        assertEquals("1.0", ScorecardService.formatOvers(6));
        assertEquals("2.3", ScorecardService.formatOvers(15));
    }
}
