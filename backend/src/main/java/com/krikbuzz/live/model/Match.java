package com.krikbuzz.live.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "matches")
public class Match {

    @Id
    private String id;

    private String title;
    private String series;
    private String venue;
    private String teamA;
    private String teamAShort;
    private String teamB;
    private String teamBShort;
    private List<String> teamAPlayers;
    private List<String> teamBPlayers;

    private int oversLimit;
    private String status; // LIVE, COMPLETED, UPCOMING
    private boolean autoSimulate;

    // Monotonically increasing round number so demo match can loop forever while seq strictly increases
    private int currentRound = 1;
    private int currentInnings = 1; // 1 or 2
    private long lastSeq = 0;
    private long roundStartSeq = 0;
    private String lastResult;

    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public Match() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getSeries() { return series; }
    public void setSeries(String series) { this.series = series; }

    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }

    public String getTeamA() { return teamA; }
    public void setTeamA(String teamA) { this.teamA = teamA; }

    public String getTeamAShort() { return teamAShort; }
    public void setTeamAShort(String teamAShort) { this.teamAShort = teamAShort; }

    public String getTeamB() { return teamB; }
    public void setTeamB(String teamB) { this.teamB = teamB; }

    public String getTeamBShort() { return teamBShort; }
    public void setTeamBShort(String teamBShort) { this.teamBShort = teamBShort; }

    public List<String> getTeamAPlayers() { return teamAPlayers; }
    public void setTeamAPlayers(List<String> teamAPlayers) { this.teamAPlayers = teamAPlayers; }

    public List<String> getTeamBPlayers() { return teamBPlayers; }
    public void setTeamBPlayers(List<String> teamBPlayers) { this.teamBPlayers = teamBPlayers; }

    public int getOversLimit() { return oversLimit; }
    public void setOversLimit(int oversLimit) { this.oversLimit = oversLimit; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public boolean isAutoSimulate() { return autoSimulate; }
    public void setAutoSimulate(boolean autoSimulate) { this.autoSimulate = autoSimulate; }

    public int getCurrentRound() { return currentRound; }
    public void setCurrentRound(int currentRound) { this.currentRound = currentRound; }

    public int getCurrentInnings() { return currentInnings; }
    public void setCurrentInnings(int currentInnings) { this.currentInnings = currentInnings; }

    public long getLastSeq() { return lastSeq; }
    public void setLastSeq(long lastSeq) { this.lastSeq = lastSeq; }

    public long getRoundStartSeq() { return roundStartSeq; }
    public void setRoundStartSeq(long roundStartSeq) { this.roundStartSeq = roundStartSeq; }

    public String getLastResult() { return lastResult; }
    public void setLastResult(String lastResult) { this.lastResult = lastResult; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
