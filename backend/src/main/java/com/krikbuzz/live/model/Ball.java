package com.krikbuzz.live.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "balls")
@CompoundIndexes({
        @CompoundIndex(name = "match_seq_idx", def = "{'matchId': 1, 'seq': 1}", unique = true),
        @CompoundIndex(name = "match_round_innings_over_idx", def = "{'matchId': 1, 'round': 1, 'innings': 1, 'over': 1}")
})
public class Ball {

    @Id
    private String id;

    private String matchId;
    private long seq; // Strictly increasing per match, never resets even on demo loops
    private int round; // Which match loop/round this ball belongs to (scorecard aggregates current round)
    private int innings; // 1 or 2
    private int over; // 1-based over number (1..oversLimit)
    private int ballInOver; // 1..6 for legal balls (or current legal ball count + 1 for extras)
    private String overLabel; // e.g. "0.1", "0.2", ..., "1.0", "1.1" (cricket notation)

    private String battingTeam;
    private String bowlingTeam;
    private String batter;
    private String nonStriker;
    private String bowler;

    private int runsBat;
    private int runsExtra;
    private int totalRuns; // runsBat + runsExtra
    private String extraType; // null, "WD", "NB", "B", "LB"
    private boolean legalBall;

    private boolean wicket;
    private String wicketType; // null, "CAUGHT", "BOWLED", "LBW", "RUN OUT", "STUMPED"
    private String dismissedBatter;

    // Running innings totals right after this delivery (for instant UI display + replay fidelity)
    private int inningsRuns;
    private int inningsWickets;
    private int inningsLegalBalls;
    private String scoreText; // e.g. "45/2"
    private String eventBadge; // "0", "1", "2", "3", "4", "6", "W", "WD", "NB", "LB"

    private String commentary;
    private String commentarySource; // "ai" | "template" | "pending"

    private Instant createdAt = Instant.now();

    public Ball() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }

    public long getSeq() { return seq; }
    public void setSeq(long seq) { this.seq = seq; }

    public int getRound() { return round; }
    public void setRound(int round) { this.round = round; }

    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }

    public int getOver() { return over; }
    public void setOver(int over) { this.over = over; }

    public int getBallInOver() { return ballInOver; }
    public void setBallInOver(int ballInOver) { this.ballInOver = ballInOver; }

    public String getOverLabel() { return overLabel; }
    public void setOverLabel(String overLabel) { this.overLabel = overLabel; }

    public String getBattingTeam() { return battingTeam; }
    public void setBattingTeam(String battingTeam) { this.battingTeam = battingTeam; }

    public String getBowlingTeam() { return bowlingTeam; }
    public void setBowlingTeam(String bowlingTeam) { this.bowlingTeam = bowlingTeam; }

    public String getBatter() { return batter; }
    public void setBatter(String batter) { this.batter = batter; }

    public String getNonStriker() { return nonStriker; }
    public void setNonStriker(String nonStriker) { this.nonStriker = nonStriker; }

    public String getBowler() { return bowler; }
    public void setBowler(String bowler) { this.bowler = bowler; }

    public int getRunsBat() { return runsBat; }
    public void setRunsBat(int runsBat) { this.runsBat = runsBat; }

    public int getRunsExtra() { return runsExtra; }
    public void setRunsExtra(int runsExtra) { this.runsExtra = runsExtra; }

    public int getTotalRuns() { return totalRuns; }
    public void setTotalRuns(int totalRuns) { this.totalRuns = totalRuns; }

    public String getExtraType() { return extraType; }
    public void setExtraType(String extraType) { this.extraType = extraType; }

    public boolean isLegalBall() { return legalBall; }
    public void setLegalBall(boolean legalBall) { this.legalBall = legalBall; }

    public boolean isWicket() { return wicket; }
    public void setWicket(boolean wicket) { this.wicket = wicket; }

    public String getWicketType() { return wicketType; }
    public void setWicketType(String wicketType) { this.wicketType = wicketType; }

    public String getDismissedBatter() { return dismissedBatter; }
    public void setDismissedBatter(String dismissedBatter) { this.dismissedBatter = dismissedBatter; }

    public int getInningsRuns() { return inningsRuns; }
    public void setInningsRuns(int inningsRuns) { this.inningsRuns = inningsRuns; }

    public int getInningsWickets() { return inningsWickets; }
    public void setInningsWickets(int inningsWickets) { this.inningsWickets = inningsWickets; }

    public int getInningsLegalBalls() { return inningsLegalBalls; }
    public void setInningsLegalBalls(int inningsLegalBalls) { this.inningsLegalBalls = inningsLegalBalls; }

    public String getScoreText() { return scoreText; }
    public void setScoreText(String scoreText) { this.scoreText = scoreText; }

    public String getEventBadge() { return eventBadge; }
    public void setEventBadge(String eventBadge) { this.eventBadge = eventBadge; }

    public String getCommentary() { return commentary; }
    public void setCommentary(String commentary) { this.commentary = commentary; }

    public String getCommentarySource() { return commentarySource; }
    public void setCommentarySource(String commentarySource) { this.commentarySource = commentarySource; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
