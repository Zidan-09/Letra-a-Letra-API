package com.letraaletra.api.features.matchmaking.infrastructure.scheduler;

import com.letraaletra.api.features.game.application.input.CancelPreparationInput;
import com.letraaletra.api.features.game.application.output.CancelPreparationOutput;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.Preparation;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.infrastructure.websocket.MatchPreparationNotifier;
import com.letraaletra.api.shared.application.port.OperationContext;
import com.letraaletra.api.shared.application.usecase.UseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ScheduledPreparationTimeoutManager")
class ScheduledPreparationTimeoutManagerTest {

    @Mock
    private UseCase<CancelPreparationInput, CancelPreparationOutput> cancelUseCase;

    @Mock
    private MatchPreparationNotifier preparationNotifier;

    @Mock
    private OperationContext operationContext;

    private ScheduledPreparationTimeoutManager manager;

    @BeforeEach
    void setUp() {
        manager = new ScheduledPreparationTimeoutManager(cancelUseCase, preparationNotifier, operationContext);
        lenient().doAnswer(inv -> {
                    ((Runnable) inv.getArgument(2)).run();
                    return null;
                }).when(operationContext).runAsOperation(any(), any(), any());
    }

    @Test
    @DisplayName("timeout cancela preparacao e notifica PREPARATION_EXPIRED")
    void shouldCancelAndNotifyOnTimeout() throws Exception {
        Game game = Game.create("CODE1", "default-match", new RoomSettings(true, true), GameType.MATCHMAKING);
        setPreparation(game, Instant.now().minusSeconds(1));

        when(cancelUseCase.execute(any()))
                .thenReturn(new CancelPreparationOutput(game, true, List.of()));

        manager.start(game);

        Thread.sleep(300);

        verify(preparationNotifier, timeout(2000)).notifyPreparationExpired(game);
    }

    @Test
    @DisplayName("cancel impede execucao posterior")
    void shouldNotRunAfterCancel() throws Exception {
        Game game = Game.create("CODE2", "default-match", new RoomSettings(true, true), GameType.MATCHMAKING);
        // Deadline no futuro (2s): garante que o cancel() roda ANTES do
        // disparo. Com deadline vencido o delay e 0ms e o worker do
        // scheduler pode disparar antes do cancel() em runner lento (flake).
        setPreparation(game, Instant.now().plusSeconds(2));

        manager.start(game);
        manager.cancel(game);

        Thread.sleep(300);

        verify(cancelUseCase, never()).execute(any());
        verify(preparationNotifier, never()).notifyPreparationExpired(any());
    }

    private void setPreparation(Game game, Instant deadline) {
        try {
            var field = Game.class.getDeclaredField("preparation");
            field.setAccessible(true);
            field.set(game, new Preparation(deadline));
            var status = Game.class.getDeclaredField("gameStatus");
            status.setAccessible(true);
            status.set(game, com.letraaletra.api.features.game.domain.GameStatus.PREPARING);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
