package com.krikbuzz.live.repository;

import com.krikbuzz.live.model.Prediction;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PredictionRepository extends MongoRepository<Prediction, String> {
    Optional<Prediction> findByMatchIdAndRoundAndUserIdAndInningsAndOver(
            String matchId, int round, String userId, int innings, int over
    );
    List<Prediction> findByMatchIdAndRoundAndInningsAndOverAndScoredFalse(
            String matchId, int round, int innings, int over
    );
    List<Prediction> findByMatchIdAndRoundAndUserIdOrderByCreatedAtDesc(
            String matchId, int round, String userId
    );
    List<Prediction> findByMatchIdAndScoredTrue(String matchId);
    List<Prediction> findByMatchIdAndRound(String matchId, int round);
}
