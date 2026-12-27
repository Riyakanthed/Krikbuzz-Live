package com.krikbuzz.live.controller;

import com.krikbuzz.live.service.AiClientService;
import com.krikbuzz.live.ws.MatchWebSocketHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final MatchWebSocketHandler webSocketHandler;
    private final AiClientService aiClientService;

    public HealthController(MatchWebSocketHandler webSocketHandler, AiClientService aiClientService) {
        this.webSocketHandler = webSocketHandler;
        this.aiClientService = aiClientService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "ok");
        res.put("wsConnections", webSocketHandler.getTotalActiveConnections());
        res.put("aiProvider", aiClientService.getActiveProvider());
        return res;
    }
}
