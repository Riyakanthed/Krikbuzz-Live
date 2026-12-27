package com.krikbuzz.live.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public class MatchDtos {

    public record PredictionRequest(
            @Min(1) @Max(2) int innings,
            @Min(1) int over,
            @NotBlank @Pattern(regexp = "0-5|6-10|11\\+", message = "bucket must be one of 0-5, 6-10, 11+")
            String bucket
    ) {}

    public record ChatRequest(
            @NotBlank @Size(min = 1, max = 500) String text
    ) {}

    public record AskRequest(
            @NotBlank @Size(min = 1, max = 400) String question
    ) {}

    public record AskResponse(String answer, boolean grounded, String source, List<String> citations) {}

    public record SimulateRequest(String action) {}

    public record LeaderboardEntry(
            int rank,
            String userId,
            String name,
            int points,
            int exactHits,
            int closeHits,
            int totalPredictions
    ) {}
}
