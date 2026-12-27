package com.krikbuzz.live.repository;

import com.krikbuzz.live.model.Match;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface MatchRepository extends MongoRepository<Match, String> {
    List<Match> findByAutoSimulateTrue();
}
