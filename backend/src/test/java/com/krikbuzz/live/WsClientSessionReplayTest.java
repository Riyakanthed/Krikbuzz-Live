package com.krikbuzz.live;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.live.ws.WsClientSession;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WsClientSessionReplayTest {

    @Test
    void replaysMissedBallsBeforeLiveAndDeduplicatesOverlappingSeq() throws Exception {
        WebSocketSession raw = mock(WebSocketSession.class);
        when(raw.isOpen()).thenReturn(true);
        when(raw.getId()).thenReturn("s1");

        WsClientSession client = new WsClientSession(raw, "demo", 2, new ObjectMapper());

        // Live balls 4 and 5 arrive WHILE DB replay is still running
        client.deliverLiveBall(4, "{\"type\":\"ball\",\"seq\":4}");
        client.deliverLiveBall(5, "{\"type\":\"ball\",\"seq\":5}");

        // DB replay delivers missed balls 3 and 4 (seq 4 overlaps!)
        client.sendReplayBall(3, "{\"type\":\"ball\",\"seq\":3}");
        client.sendReplayBall(4, "{\"type\":\"ball\",\"seq\":4}");

        // Finish replay flushes pending buffered live balls > 4 (i.e. 5 only!)
        client.finishReplay();

        // Duplicate live 5 ignored, new live 6 delivered
        client.deliverLiveBall(5, "{\"type\":\"ball\",\"seq\":5}");
        client.deliverLiveBall(6, "{\"type\":\"ball\",\"seq\":6}");

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(raw, atLeastOnce()).sendMessage(captor.capture());

        List<String> sent = captor.getAllValues().stream().map(TextMessage::getPayload).toList();
        assertEquals(List.of(
                "{\"type\":\"ball\",\"seq\":3}",
                "{\"type\":\"ball\",\"seq\":4}",
                "{\"type\":\"ball\",\"seq\":5}",
                "{\"type\":\"ball\",\"seq\":6}"
        ), sent);
    }
}
