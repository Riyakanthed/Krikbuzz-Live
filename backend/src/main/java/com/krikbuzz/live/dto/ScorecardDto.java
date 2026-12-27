package com.krikbuzz.live.dto;

import java.util.List;

public class ScorecardDto {

    public record BatterStat(
            String name,
            int runs,
            int balls,
            int fours,
            int sixes,
            double strikeRate,
            boolean out,
            String dismissal,
            boolean onStrike
    ) {}

    public record BowlerStat(
            String name,
            String overs,
            int legalBalls,
            int maidens,
            int runs,
            int wickets,
            double economy
    ) {}

    public record FallOfWicket(int wicketNumber, int runs, String over, String batter) {}

    public record OverSummary(int innings, int over, int runs, int wickets, List<String> balls) {}

    public record ExtrasSummary(int wides, int noBalls, int byes, int legByes, int total) {}

    public record InningsScore(
            int innings,
            String battingTeam,
            String bowlingTeam,
            int runs,
            int wickets,
            int legalBalls,
            String overs,
            double runRate,
            ExtrasSummary extras,
            List<BatterStat> batters,
            List<BowlerStat> bowlers,
            List<FallOfWicket> fallOfWickets,
            List<OverSummary> overSummaries
    ) {}

    public record Scorecard(
            String matchId,
            int round,
            int oversLimit,
            int currentInnings,
            int currentOver, // 1-based currently active over (locked for predictions)
            int nextPredictableOver, // 1-based next over not yet started
            String status,
            String result,
            Integer target,
            Integer runsNeeded,
            Integer ballsRemaining,
            Double requiredRunRate,
            String activeStriker,
            String activeNonStriker,
            String activeBowler,
            List<String> recentBalls,
            long lastSeq,
            InningsScore currentInningsScore,
            List<InningsScore> inningsScores
    ) {}
}
