package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.command.MarkPlayerReadyActorCommand;
import com.letraaletra.api.features.game.domain.actor.result.MarkPlayerReadyResult;
import com.letraaletra.api.features.game.domain.preparation.port.PreparationTimeoutManager;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("MarkPlayerReadyUseCase")
class MarkPlayerReadyUseCaseTest {

    @Mock
    private ActorManager<Game> actorManager;

    @Mock
    private Actor actor;

    @Mock
    private TurnTimeoutManager turnTimeoutManager;

    @Mock
    private PreparationTimeoutManager preparationTimeoutManager;

    @Mock
    private Game game;

    private MarkPlayerReadyUseCase useCase;
    private UUID gameId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        useCase = new MarkPlayerReadyUseCase(actorManager, turnTimeoutManager, preparationTimeoutManager);
        gameId = UUID.randomUUID();
        userId = UUID.randomUUID();
        lenient().when(actorManager.get(gameId)).thenReturn(actor);
    }

    @Test
    @DisplayName("READY parcial nao cancela timeout nem inicia")
    void shouldNotStartOnPartialReady() {
        Instant startAt = Instant.now();
        when(actor.enqueueCommand(any(MarkPlayerReadyActorCommand.class)))
                .thenReturn(CompletableFuture.completedFuture(
                        new MarkPlayerReadyResult(game, true, false, startAt)));

        MarkPlayerReadyOutput output = useCase.execute(new MarkPlayerReadyInput(gameId, userId));

        assertFalse(output.startedNow());
        verify(preparationTimeoutManager, never()).cancel(any());
    }

    @Test
    @DisplayName("READY completo cancela timeout de preparacao")
    void shouldCancelPreparationTimeoutOnStart() {
        Instant startAt = Instant.now();
        when(actor.enqueueCommand(any(MarkPlayerReadyActorCommand.class)))
                .thenReturn(CompletableFuture.completedFuture(
                        new MarkPlayerReadyResult(game, true, true, startAt)));

        MarkPlayerReadyOutput output = useCase.execute(new MarkPlayerReadyInput(gameId, userId));

        assertTrue(output.startedNow());
        assertEquals(startAt, output.startAt());
        verify(preparationTimeoutManager, times(1)).cancel(game);

        ArgumentCaptor<MarkPlayerReadyActorCommand> captor = ArgumentCaptor.forClass(MarkPlayerReadyActorCommand.class);
        verify(actor).enqueueCommand(captor.capture());
        assertNotNull(captor.getValue());
    }
}
