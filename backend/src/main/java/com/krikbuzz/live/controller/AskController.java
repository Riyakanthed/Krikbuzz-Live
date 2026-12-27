package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.MatchDtos.AskRequest;
import com.krikbuzz.live.dto.MatchDtos.AskResponse;
import com.krikbuzz.live.service.AskMatchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches/{id}")
public class AskController {

    private final AskMatchService askMatchService;

    public AskController(AskMatchService askMatchService) {
        this.askMatchService = askMatchService;
    }

    @PostMapping("/ask")
    public AskResponse ask(
            @PathVariable String id,
            @Valid @RequestBody AskRequest request
    ) {
        return askMatchService.ask(id, request.question());
    }
}
