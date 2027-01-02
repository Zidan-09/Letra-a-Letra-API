package com.letraaletra.api.features.matchmaking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.infrastructure.websocket.MatchPreparationNotifier;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.MatchReadyWsRequest;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unitario do handler READY no Quarkus. Sem Mockito (ausente do classpath de
 * testes do modulo): stubs manuais, mesmo padrao de ApiInfoProviderImplTest.
 */
@DisplayName("MatchReadyHandler (READY, Quarkus)")
class MatchReadyHandlerTest {

    private FakeReadyUseCase useCase;
    private FakeNotifier notifier;
    private MatchReadyHandler handler;
    private UUID userId;
    private UUID gameId;
    private WsSessionContext session;
    private Game game;

    @BeforeEach
    void setUp() {
        useCase = new FakeReadyUseCase();
        notifier = new FakeNotifier();
        handler = new MatchReadyHandler();
        handler.useCase = useCase;
        handler.preparationNotifier = notifier;
        userId = UUID.randomUUID();
        game = Game.create("CODE1", "default-match", new RoomSettings(true, true), GameType.MATCHMAKING);
        gameId = game.getId();
        session = new WsSessionContext("session-1", userId.toString());
    }

    @Test
    @DisplayName("READY parcial nao envia START")
    void shouldNotSendStartOnPartialReady() {
        useCase.nextOutput = new MarkPlayerReadyOutput(game, true, false, null);

        handler.handle(new MatchReadyWsRequest(gameId.toString()), session);

        assertEquals(1, useCase.calls.get());
        assertEquals(userId, useCase.lastInput.userId());
        assertEquals(gameId, useCase.lastInput.gameId());
        assertEquals(0, notifier.startedCount.get());
    }

    @Test
    @DisplayName("segundo READY envia START com startAt do servidor para ambos")
    void shouldSendStartWhenBothReady() {
        Instant startAt = Instant.now();
        useCase.nextOutput = new MarkPlayerReadyOutput(game, true, true, startAt);

        handler.handle(new MatchReadyWsRequest(gameId.toString()), session);

        assertEquals(1, notifier.startedCount.get());
        assertEquals(game, notifier.lastStartedGame.get());
        assertEquals(startAt, notifier.lastStartAt.get());
        assertTrue(notifier.startedCount.get() == 1);
        assertEquals(MatchReadyWsRequest.class, handler.getType());
    }

    private static final class FakeReadyUseCase implements UseCase<MarkPlayerReadyInput, MarkPlayerReadyOutput> {
        final AtomicInteger calls = new AtomicInteger();
        volatile MarkPlayerReadyInput lastInput;
        MarkPlayerReadyOutput nextOutput;

        @Override
        public MarkPlayerReadyOutput execute(MarkPlayerReadyInput input) {
            calls.incrementAndGet();
            lastInput = input;
            return nextOutput;
        }
    }

    private static final class FakeNotifier extends MatchPreparationNotifier {
        final AtomicInteger startedCount = new AtomicInteger();
        final AtomicReference<Game> lastStartedGame = new AtomicReference<>();
        final AtomicReference<Instant> lastStartAt = new AtomicReference<>();

        @Override
        public void notifyStarted(Game game, Instant startAt) {
            startedCount.incrementAndGet();
            lastStartedGame.set(game);
            lastStartAt.set(startAt);
        }
    }
}
