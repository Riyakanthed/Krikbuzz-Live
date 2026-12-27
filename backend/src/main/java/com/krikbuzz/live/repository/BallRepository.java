package com.krikbuzz.live.repository;

import com.krikbuzz.live.model.Ball;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface BallRepository extends MongoRepository<Ball, String> {
    List<Ball> findByMatchIdAndSeqGreaterThanOrderBySeqAsc(String matchId, long since);
    List<Ball> findByMatchIdAndRoundOrderBySeqAsc(String matchId, int round);
    List<Ball> findByMatchIdAndRoundAndInningsOrderBySeqAsc(String matchId, int round, int innings);
    List<Ball> findByMatchIdAndRoundAndInningsAndOverOrderBySeqAsc(String matchId, int round, int innings, int over);
    Optional<Ball> findByMatchIdAndSeq(String matchId, long seq);
    Optional<Ball> findTopByMatchIdOrderBySeqDesc(String matchId);
    void deleteByMatchIdAndSeqLessThan(String matchId, long seq);
}
