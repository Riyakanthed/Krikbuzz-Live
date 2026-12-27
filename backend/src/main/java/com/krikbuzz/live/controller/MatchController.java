package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.MatchDtos.SimulateRequest;
import com.krikbuzz.live.dto.ScorecardDto.Scorecard;
import com.krikbuzz.live.exception.ApiException;
import com.krikbuzz.live.model.Ball;
import com.krikbuzz.live.model.InningsSummary;
import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.service.BallSimulatorService;
import com.krikbuzz.live.service.InningsSummaryService;
import com.krikbuzz.live.service.ScorecardService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final ScorecardService scorecardService;
    private final InningsSummaryService inningsSummaryService;
    private final BallSimulatorService simulatorService;

    public MatchController(
            MatchRepository matchRepository,
            BallRepository ballRepository,
            ScorecardService scorecardService,
            InningsSummaryService inningsSummaryService,
            BallSimulatorService simulatorService
    ) {
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.scorecardService = scorecardService;
        this.inningsSummaryService = inningsSummaryService;
        this.simulatorService = simulatorService;
    }

    @GetMapping
    public Map<String, Object> listMatches() {
        List<Match> matches = matchRepository.findAll();
        List<Map<String, Object>> payload = new ArrayList<>();
        for (Match m : matches) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.getId());
            item.put("title", m.getTitle());
            item.put("series", m.getSeries());
            item.put("venue", m.getVenue());
            item.put("teamA", m.getTeamA());
            item.put("teamAShort", m.getTeamAShort());
            item.put("teamB", m.getTeamB());
            item.put("teamBShort", m.getTeamBShort());
            item.put("oversLimit", m.getOversLimit());
            item.put("status", m.getStatus());
            item.put("autoSimulate", m.isAutoSimulate());
            item.put("currentRound", m.getCurrentRound());
            item.put("currentInnings", m.getCurrentInnings());
            item.put("lastSeq", m.getLastSeq());
            item.put("lastResult", m.getLastResult());
            item.put("scorecard", scorecardService.computeScorecard(m));
            payload.add(item);
        }
        return Map.of("matches", payload);
    }

    @GetMapping("/{id}")
    public Map<String, Object> getMatch(@PathVariable String id) {
        Match match = matchRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));
        Scorecard scorecard = scorecardService.computeScorecard(match);
        List<InningsSummary> summaries = inningsSummaryService.getSummaries(id, match.getCurrentRound());
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("match", match);
        res.put("scorecard", scorecard);
        res.put("summaries", summaries);
        return res;
    }

    @GetMapping("/{id}/balls")
    public Map<String, Object> getBallsSince(
            @PathVariable String id,
            @RequestParam(name = "since", defaultValue = "0") long since
    ) {
        if (!matchRepository.existsById(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Match not found");
        }
        long safeSince = Math.max(0L, since);
        List<Ball> balls = ballRepository.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(id, safeSince);
        return Map.of("matchId", id, "since", safeSince, "balls", balls);
    }

    @GetMapping("/{id}/summaries")
    public Map<String, Object> getSummaries(@PathVariable String id) {
        Match match = matchRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));
        List<InningsSummary> summaries = inningsSummaryService.getSummaries(id, match.getCurrentRound());
        return Map.of("matchId", id, "summaries", summaries);
    }

    @PostMapping("/{id}/simulate")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> simulate(
            @PathVariable String id,
            @RequestBody(required = false) SimulateRequest request
    ) {
        String action = request != null ? request.action() : "step";
        return simulatorService.handleAdminAction(id, action);
    }
}
