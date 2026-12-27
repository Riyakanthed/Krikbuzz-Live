package com.krikbuzz.live.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "innings_summaries")
@CompoundIndex(name = "summary_match_round_innings_idx", def = "{'matchId': 1, 'round': 1, 'innings': 1}", unique = true)
public class InningsSummary {

    @Id
    private String id;

    private String matchId;
    private int round;
    private int innings;
    private String battingTeam;
    private String bowlingTeam;
    private int runs;
    private int wickets;
    private String overs;
    private List<String> highlights; // Exactly 3 grounded highlights
    private String source; // "ai" | "template"
    private Instant createdAt = Instant.now();

    public InningsSummary() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }

    public int getRound() { return round; }
    public void setRound(int round) { this.round = round; }

    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }

    public String getBattingTeam() { return battingTeam; }
    public void setBattingTeam(String battingTeam) { this.battingTeam = battingTeam; }

    public String getBowlingTeam() { return bowlingTeam; }
    public void setBowlingTeam(String bowlingTeam) { this.bowlingTeam = bowlingTeam; }

    public int getRuns() { return runs; }
    public void setRuns(int runs) { this.runs = runs; }

    public int getWickets() { return wickets; }
    public void setWickets(int wickets) { this.wickets = wickets; }

    public String getOvers() { return overs; }
    public void setOvers(String overs) { this.overs = overs; }

    public List<String> getHighlights() { return highlights; }
    public void setHighlights(List<String> highlights) { this.highlights = highlights; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
