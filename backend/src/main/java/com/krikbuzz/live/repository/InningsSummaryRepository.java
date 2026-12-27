package com.krikbuzz.live.repository;

import com.krikbuzz.live.model.InningsSummary;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface InningsSummaryRepository extends MongoRepository<InningsSummary, String> {
    List<InningsSummary> findByMatchIdAndRoundOrderByInningsAsc(String matchId, int round);
    Optional<InningsSummary> findByMatchIdAndRoundAndInnings(String matchId, int round, int innings);
}
