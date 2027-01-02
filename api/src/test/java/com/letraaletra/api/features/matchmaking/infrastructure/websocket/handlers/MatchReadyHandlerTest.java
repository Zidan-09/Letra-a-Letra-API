package com.letraaletra.api.features.matchmaking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.infrastructure.websocket.MatchPreparationNotifier;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.MatchReadyWsRequest;
import com.letraaletra.api.shared.application.usecase.UseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("MatchReadyHandler (READY)")
class MatchReadyHandlerTest {

    @Mock
    private UseCase<com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput,
            MarkPlayerReadyOutput> useCase;

    @Mock
    private MatchPreparationNotifier preparationNotifier;

    @Mock
    private WebSocketSession session;

    @Mock
    private Game game;

    private MatchReadyHandler handler;
    private UUID userId;
    private UUID gameId;

    @BeforeEach
    void setUp() {
        handler = new MatchReadyHandler(useCase, preparationNotifier);
        userId = UUID.randomUUID();
        gameId = UUID.randomUUID();
        lenient().when(session.getAttributes()).thenReturn(Map.of("userId", userId.toString()));
        lenient().when(game.getId()).thenReturn(gameId);
    }

    @Test
    @DisplayName("READY parcial nao envia START")
    void shouldNotSendStartOnPartialReady() {
        when(useCase.execute(any())).thenReturn(
                new MarkPlayerReadyOutput(game, true, false, null));

        handler.handle(new MatchReadyWsRequest(gameId.toString()), session);

        verify(preparationNotifier, never()).notifyStarted(any(), any());
    }

    @Test
    @DisplayName("segundo READY envia START com startAt do servidor para ambos")
    void shouldSendStartWhenBothReady() {
        Instant startAt = Instant.now();
        when(useCase.execute(any())).thenReturn(
                new MarkPlayerReadyOutput(game, true, true, startAt));

        handler.handle(new MatchReadyWsRequest(gameId.toString()), session);

        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        verify(preparationNotifier).notifyStarted(eq(game), captor.capture());

        assertEquals(startAt, captor.getValue());
        assertEquals(MatchReadyWsRequest.class, handler.getType());
    }
}
