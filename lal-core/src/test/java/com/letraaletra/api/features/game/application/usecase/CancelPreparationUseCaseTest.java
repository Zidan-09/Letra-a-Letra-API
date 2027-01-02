package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.features.game.application.input.CancelPreparationInput;
import com.letraaletra.api.features.game.application.output.CancelPreparationOutput;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.command.CancelPreparationActorCommand;
import com.letraaletra.api.features.game.domain.actor.result.CancelPreparationResult;
import com.letraaletra.api.features.game.domain.participant.Participants;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CancelPreparationUseCase")
class CancelPreparationUseCaseTest {

    @Mock
    private ActorManager<Game> actorManager;

    @Mock
    private Actor actor;

    @Mock
    private UserRepository userRepository;

    @Mock
    private Game game;

    @Mock
    private Participants participants;

    @Mock
    private User user;

    private CancelPreparationUseCase useCase;
    private UUID gameId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        useCase = new CancelPreparationUseCase(actorManager, userRepository);
        gameId = UUID.randomUUID();
        userId = UUID.randomUUID();
        lenient().when(actorManager.get(gameId)).thenReturn(actor);
        lenient().when(actor.getGame()).thenReturn(game);
        lenient().when(game.getParticipants()).thenReturn(participants);
        lenient().when(participants.getIds()).thenReturn(List.of(userId));
        lenient().when(user.getUserId()).thenReturn(userId);
        lenient().when(userRepository.findUsersById(List.of(userId))).thenReturn(List.of(user));
    }

    @Test
    @DisplayName("cancelamento remove ator e persiste usuarios liberados")
    void shouldRemoveActorAndSaveUsersWhenCanceled() {
        when(game.getId()).thenReturn(gameId);
        when(actor.enqueueCommand(any(CancelPreparationActorCommand.class)))
                .thenReturn(CompletableFuture.completedFuture(
                        new CancelPreparationResult(game, true, List.of(userId))));

        CancelPreparationOutput output = useCase.execute(new CancelPreparationInput(gameId));

        assertTrue(output.canceled());
        verify(userRepository).saveAll(List.of(user));
        verify(actorManager).remove(gameId);
    }

    @Test
    @DisplayName("cancelamento repetido e no-op")
    void shouldBeNoOpWhenAlreadyCanceled() {
        when(actor.enqueueCommand(any(CancelPreparationActorCommand.class)))
                .thenReturn(CompletableFuture.completedFuture(
                        new CancelPreparationResult(game, false, List.of(userId))));

        CancelPreparationOutput output = useCase.execute(new CancelPreparationInput(gameId));

        assertFalse(output.canceled());
        verify(userRepository, never()).saveAll(any());
        verify(actorManager, never()).remove(any());
    }
}
