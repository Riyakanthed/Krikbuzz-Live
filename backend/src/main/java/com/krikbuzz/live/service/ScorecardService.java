package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.ScorecardDto.BatterStat;
import com.krikbuzz.live.dto.ScorecardDto.BowlerStat;
import com.krikbuzz.live.dto.ScorecardDto.ExtrasSummary;
import com.krikbuzz.live.dto.ScorecardDto.FallOfWicket;
import com.krikbuzz.live.dto.ScorecardDto.InningsScore;
import com.krikbuzz.live.dto.ScorecardDto.OverSummary;
import com.krikbuzz.live.dto.ScorecardDto.Scorecard;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.repository.BallRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure, deterministic scorecard engine computed strictly from persisted Ball documents.
 * Zero drift, zero hallucination — every single stat is derived from ball-by-ball truth.
 */
@Service
public class ScorecardService {

    private final BallRepository ballRepository;

    public ScorecardService(BallRepository ballRepository) {
        this.ballRepository = ballRepository;
    }

    public Scorecard computeScorecard(Match match) {
        List<Ball> roundBalls = ballRepository.findByMatchIdAndRoundOrderBySeqAsc(
                match.getId(), match.getCurrentRound()
        );
        return computeFromBalls(match, roundBalls);
    }

    public Scorecard computeFromBalls(Match match, List<Ball> roundBalls) {
        List<Ball> inn1Balls = new ArrayList<>();
        List<Ball> inn2Balls = new ArrayList<>();
        for (Ball b : roundBalls) {
            if (b.getInnings() == 1) {
                inn1Balls.add(b);
            } else if (b.getInnings() == 2) {
                inn2Balls.add(b);
            }
        }

        List<InningsScore> inningsScores = new ArrayList<>();
        InningsScore inn1 = computeInnings(1, match.getTeamA(), match.getTeamB(), inn1Balls);
        inningsScores.add(inn1);

        InningsScore inn2 = null;
        if (!inn2Balls.isEmpty() || match.getCurrentInnings() == 2) {
            inn2 = computeInnings(2, match.getTeamB(), match.getTeamA(), inn2Balls);
            inningsScores.add(inn2);
        }

        InningsScore current = (match.getCurrentInnings() == 2 && inn2 != null) ? inn2 : inn1;
        List<Ball> currentBalls = (match.getCurrentInnings() == 2) ? inn2Balls : inn1Balls;

        // Current over logic (1-based):
        // If 0 balls bowled in innings -> no over started yet (currentOver=0, nextPredictableOver=1).
        // If any ball of over K has been bowled -> over K is LOCKED (currentOver=maxStartedOver, nextPredictableOver=maxStartedOver+1).
        // Exception: if over K is complete (6 legal balls), currentOver=K, nextPredictableOver=K+1.
        int maxStartedOver = 0;
        for (Ball b : currentBalls) {
            if (b.getOver() > maxStartedOver) {
                maxStartedOver = b.getOver();
            }
        }
        int nextPredictableOver = maxStartedOver + 1;

        Integer target = null;
        Integer runsNeeded = null;
        Integer ballsRemaining = null;
        Double requiredRunRate = null;
        if (match.getCurrentInnings() == 2) {
            target = inn1.runs() + 1;
            int needed = Math.max(0, target - current.runs());
            int remaining = Math.max(0, match.getOversLimit() * 6 - current.legalBalls());
            runsNeeded = needed;
            ballsRemaining = remaining;
            requiredRunRate = remaining > 0 ? round2((needed * 6.0) / remaining) : 0.0;
        }

        String activeStriker = null;
        String activeNonStriker = null;
        String activeBowler = null;
        if (!currentBalls.isEmpty()) {
            Ball last = currentBalls.get(currentBalls.size() - 1);
            activeStriker = last.getBatter();
            activeNonStriker = last.getNonStriker();
            activeBowler = last.getBowler();
        } else {
            List<String> battingSquad = match.getCurrentInnings() == 1
                    ? match.getTeamAPlayers() : match.getTeamBPlayers();
            List<String> bowlingSquad = match.getCurrentInnings() == 1
                    ? match.getTeamBPlayers() : match.getTeamAPlayers();
            if (battingSquad != null && battingSquad.size() >= 2) {
                activeStriker = battingSquad.get(0);
                activeNonStriker = battingSquad.get(1);
            }
            if (bowlingSquad != null && !bowlingSquad.isEmpty()) {
                activeBowler = bowlingSquad.get(bowlingSquad.size() - 1);
            }
        }

        List<String> recent = new ArrayList<>();
        int start = Math.max(0, currentBalls.size() - 12);
        for (int i = start; i < currentBalls.size(); i++) {
            recent.add(currentBalls.get(i).getEventBadge());
        }

        long lastSeq = match.getLastSeq();
        if (!roundBalls.isEmpty()) {
            lastSeq = Math.max(lastSeq, roundBalls.get(roundBalls.size() - 1).getSeq());
        }

        return new Scorecard(
                match.getId(),
                match.getCurrentRound(),
                match.getOversLimit(),
                match.getCurrentInnings(),
                maxStartedOver,
                nextPredictableOver,
                match.getStatus(),
                match.getLastResult(),
                target,
                runsNeeded,
                ballsRemaining,
                requiredRunRate,
                activeStriker,
                activeNonStriker,
                activeBowler,
                recent,
                lastSeq,
                current,
                inningsScores
        );
    }

    public InningsScore computeInnings(int inningsNum, String battingTeam, String bowlingTeam, List<Ball> balls) {
        int totalRuns = 0;
        int wickets = 0;
        int legalBalls = 0;
        int wides = 0;
        int noBalls = 0;
        int byes = 0;
        int legByes = 0;

        Map<String, MutableBatter> batters = new LinkedHashMap<>();
        Map<String, MutableBowler> bowlers = new LinkedHashMap<>();
        List<FallOfWicket> fow = new ArrayList<>();
        Map<Integer, List<Ball>> byOver = new TreeMap<>();

        String lastStriker = null;
        for (Ball b : balls) {
            totalRuns += b.getTotalRuns();
            if (b.isLegalBall()) {
                legalBalls++;
            }

            String extra = b.getExtraType();
            if ("WD".equals(extra)) {
                wides += b.getRunsExtra();
            } else if ("NB".equals(extra)) {
                noBalls += b.getRunsExtra();
            } else if ("B".equals(extra)) {
                byes += b.getRunsExtra();
            } else if ("LB".equals(extra)) {
                legByes += b.getRunsExtra();
            }

            MutableBatter striker = batters.computeIfAbsent(b.getBatter(), MutableBatter::new);
            if (b.getNonStriker() != null) {
                batters.computeIfAbsent(b.getNonStriker(), MutableBatter::new);
            }
            // Wide balls don't count as balls faced by the batter in cricket
            if (!"WD".equals(extra)) {
                striker.balls++;
            }
            striker.runs += b.getRunsBat();
            if (b.getRunsBat() == 4) striker.fours++;
            if (b.getRunsBat() == 6) striker.sixes++;
            lastStriker = b.getBatter();

            MutableBowler bowler = bowlers.computeIfAbsent(b.getBowler(), MutableBowler::new);
            // Byes and leg-byes are NOT charged to the bowler
            if (!"B".equals(extra) && !"LB".equals(extra)) {
                bowler.runs += b.getTotalRuns();
            }
            if (b.isLegalBall()) {
                bowler.legalBalls++;
            }

            if (b.isWicket()) {
                wickets++;
                String dismissed = b.getDismissedBatter() != null ? b.getDismissedBatter() : b.getBatter();
                MutableBatter db = batters.computeIfAbsent(dismissed, MutableBatter::new);
                db.out = true;
                db.dismissal = formatDismissal(b);
                if (!"RUN OUT".equals(b.getWicketType())) {
                    bowler.wickets++;
                }
                fow.add(new FallOfWicket(wickets, totalRuns, formatOvers(legalBalls), dismissed));
            }

            byOver.computeIfAbsent(b.getOver(), k -> new ArrayList<>()).add(b);
        }

        List<OverSummary> overSummaries = new ArrayList<>();
        Map<String, Integer> bowlerMaidens = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<Ball>> entry : byOver.entrySet()) {
            int overNum = entry.getKey();
            List<Ball> oballs = entry.getValue();
            int overRuns = 0;
            int overWickets = 0;
            int overLegal = 0;
            List<String> badges = new ArrayList<>();
            for (Ball b : oballs) {
                overRuns += b.getTotalRuns();
                if (b.isWicket()) overWickets++;
                if (b.isLegalBall()) overLegal++;
                badges.add(b.getEventBadge());
            }
            overSummaries.add(new OverSummary(inningsNum, overNum, overRuns, overWickets, badges));
            if (overLegal == 6 && overRuns == 0 && !oballs.isEmpty()) {
                String bowlerName = oballs.get(0).getBowler();
                bowlerMaidens.merge(bowlerName, 1, Integer::sum);
            }
        }

        List<BatterStat> batterStats = new ArrayList<>();
        for (MutableBatter mb : batters.values()) {
            double sr = mb.balls > 0 ? round2((mb.runs * 100.0) / mb.balls) : 0.0;
            batterStats.add(new BatterStat(
                    mb.name,
                    mb.runs,
                    mb.balls,
                    mb.fours,
                    mb.sixes,
                    sr,
                    mb.out,
                    mb.out ? mb.dismissal : "not out",
                    !mb.out && mb.name.equals(lastStriker)
            ));
        }

        List<BowlerStat> bowlerStats = new ArrayList<>();
        for (MutableBowler mb : bowlers.values()) {
            double econ = mb.legalBalls > 0 ? round2((mb.runs * 6.0) / mb.legalBalls) : 0.0;
            bowlerStats.add(new BowlerStat(
                    mb.name,
                    formatOvers(mb.legalBalls),
                    mb.legalBalls,
                    bowlerMaidens.getOrDefault(mb.name, 0),
                    mb.runs,
                    mb.wickets,
                    econ
            ));
        }

        double runRate = legalBalls > 0 ? round2((totalRuns * 6.0) / legalBalls) : 0.0;
        ExtrasSummary extras = new ExtrasSummary(wides, noBalls, byes, legByes, wides + noBalls + byes + legByes);

        return new InningsScore(
                inningsNum,
                battingTeam,
                bowlingTeam,
                totalRuns,
                wickets,
                legalBalls,
                formatOvers(legalBalls),
                runRate,
                extras,
                batterStats,
                bowlerStats,
                fow,
                overSummaries
        );
    }

    public static String formatOvers(int legalBalls) {
        int completedOvers = legalBalls / 6;
        int balls = legalBalls % 6;
        return completedOvers + "." + balls;
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private String formatDismissal(Ball b) {
        String type = b.getWicketType() != null ? b.getWicketType() : "OUT";
        return switch (type) {
            case "BOWLED" -> "b " + b.getBowler();
            case "LBW" -> "lbw b " + b.getBowler();
            case "CAUGHT" -> "c & b " + b.getBowler();
            case "STUMPED" -> "st b " + b.getBowler();
            case "RUN OUT" -> "run out";
            default -> "out b " + b.getBowler();
        };
    }

    private static class MutableBatter {
        final String name;
        int runs;
        int balls;
        int fours;
        int sixes;
        boolean out;
        String dismissal;

        MutableBatter(String name) {
            this.name = name;
        }
    }

    private static class MutableBowler {
        final String name;
        int legalBalls;
        int runs;
        int wickets;

        MutableBowler(String name) {
            this.name = name;
        }
    }
}
