package com.krikbuzz.live.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "predictions")
@CompoundIndexes({
        @CompoundIndex(
                name = "unique_user_over_prediction",
                def = "{'matchId': 1, 'round': 1, 'userId': 1, 'innings': 1, 'over': 1}",
                unique = true
        ),
        @CompoundIndex(
                name = "match_round_innings_over_scored_idx",
                def = "{'matchId': 1, 'round': 1, 'innings': 1, 'over': 1, 'scored': 1}"
        )
})
public class Prediction {

    @Id
    private String id;

    private String matchId;
    private int round;
    private String userId;
    private String userName;
    private int innings;
    private int over; // 1-based over number
    private String bucket; // "0-5" | "6-10" | "11+"

    private boolean scored = false;
    private Integer actualRuns;
    private String actualBucket;
    private int pointsAwarded = 0; // 10 exact, 3 adjacent, 0 miss
    private String outcome; // "PENDING" | "EXACT" | "CLOSE" | "MISS"

    private Instant createdAt = Instant.now();
    private Instant scoredAt;

    public Prediction() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId; }

    public int getRound() { return round; }
    public void setRound(int round) { this.round = round; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }

    public int getOver() { return over; }
    public void setOver(int over) { this.over = over; }

    public String getBucket() { return bucket; }
    public void setBucket(String bucket) { this.bucket = bucket; }

    public boolean isScored() { return scored; }
    public void setScored(boolean scored) { this.scored = scored; }

    public Integer getActualRuns() { return actualRuns; }
    public void setActualRuns(Integer actualRuns) { this.actualRuns = actualRuns; }

    public String getActualBucket() { return actualBucket; }
    public void setActualBucket(String actualBucket) { this.actualBucket = actualBucket; }

    public int getPointsAwarded() { return pointsAwarded; }
    public void setPointsAwarded(int pointsAwarded) { this.pointsAwarded = pointsAwarded; }

    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getScoredAt() { return scoredAt; }
    public void setScoredAt(Instant scoredAt) { this.scoredAt = scoredAt; }
}
