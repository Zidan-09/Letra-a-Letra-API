package com.letraaletra.api.features.participant.application.usecase;

import com.letraaletra.api.features.game.domain.actor.command.ReconnectParticipantActorCommand;
import com.letraaletra.api.features.game.domain.exception.GameNotFoundException;
import com.letraaletra.api.features.game.domain.participant.port.DisconnectScheduler;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.participant.application.input.ReconnectParticipantInput;
import com.letraaletra.api.features.participant.application.output.ReconnectParticipantOutput;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReconnectUseCaseTest {

    @Mock
    private ActorManager<Game> actorManager;

    @Mock
    private DisconnectScheduler disconnectScheduler;

    @Mock
    private UserRepository userRepository;

    @Mock
    private QueueRepository queueRepository;

    @InjectMocks
    private ReconnectUseCase useCase;

    private UUID userId;
    private UUID gameId;
    private String sessionToken;
    private ReconnectParticipantInput input;

    @Mock
    private User mockUser;

    @Mock
    private Actor mockActor;

    @Mock
    private Game mockGame;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        gameId = UUID.randomUUID();
        sessionToken = "websocket-session-xyz";
        input = new ReconnectParticipantInput(userId, sessionToken);
    }

    @Test
    @DisplayName("Should return empty Optional immediately when the input user identifier context is null")
    void shouldReturnEmptyWhenUserIdIsNull() {
        ReconnectParticipantInput nullInput = new ReconnectParticipantInput(null, sessionToken);

        Optional<ReconnectParticipantOutput> result = useCase.execute(nullInput);

        assertTrue(result.isEmpty());
        verifyNoInteractions(userRepository, actorManager, disconnectScheduler);
    }

    @Test
    @DisplayName("Should return empty Optional when user context profile cannot be found in repository")
    void shouldReturnEmptyWhenUserNotFound() {
        when(userRepository.find(userId)).thenReturn(Optional.empty());

        Optional<ReconnectParticipantOutput> result = useCase.execute(input);

        assertTrue(result.isEmpty());
        verifyNoInteractions(actorManager, disconnectScheduler);
    }

    @Test
    @DisplayName("Should return empty Optional when user is fetched but is currently not mapped inside a live game session")
    void shouldReturnEmptyWhenUserIsNotInAGame() {
        when(userRepository.find(userId)).thenReturn(Optional.of(mockUser));
        when(mockUser.isNotInGame()).thenReturn(true);

        Optional<ReconnectParticipantOutput> result = useCase.execute(input);

        assertTrue(result.isEmpty());
        verifyNoInteractions(actorManager, disconnectScheduler);
        // fora de partida: so atualiza a sessao na fila (se houver)
        verify(queueRepository).updateSession(userId, sessionToken);
    }

    @Test
    @DisplayName("Should successfully reconnect participant via actor command, cancel pending disconnect task and return updated game structure")
    void shouldReconnectParticipantSuccessfully() {
        when(userRepository.find(userId)).thenReturn(Optional.of(mockUser));
        when(mockUser.isNotInGame()).thenReturn(false);
        when(mockUser.getCurrentGameId()).thenReturn(gameId);
        when(actorManager.get(gameId)).thenReturn(mockActor);
        when(mockActor.enqueueCommand(any(ReconnectParticipantActorCommand.class)))
                .thenReturn(CompletableFuture.completedFuture(Optional.of(mockGame)));
        when(mockGame.getId()).thenReturn(gameId);

        Optional<ReconnectParticipantOutput> result = useCase.execute(input);

        assertTrue(result.isPresent());
        assertEquals(mockGame, result.get().game());

        verify(disconnectScheduler, times(1)).cancel(userId, gameId);
        verify(userRepository, never()).save(any());
        verify(mockUser, never()).leaveGame();
    }

    @Test
    @DisplayName("Should return empty Optional when actor reports player is missing, without touching user state")
    void shouldReturnEmptyWhenParticipantIsMissingInGame() {
        when(userRepository.find(userId)).thenReturn(Optional.of(mockUser));
        when(mockUser.isNotInGame()).thenReturn(false);
        when(mockUser.getCurrentGameId()).thenReturn(gameId);
        when(actorManager.get(gameId)).thenReturn(mockActor);
        when(mockActor.enqueueCommand(any(ReconnectParticipantActorCommand.class)))
                .thenReturn(CompletableFuture.completedFuture(Optional.empty()));

        Optional<ReconnectParticipantOutput> result = useCase.execute(input);

        assertTrue(result.isEmpty());
        verifyNoInteractions(disconnectScheduler);
        verify(mockUser, never()).leaveGame();
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should return empty Optional without ejecting user when actor is not found")
    void shouldReturnEmptyWithoutEjectingUserWhenActorIsMissing() {
        when(userRepository.find(userId)).thenReturn(Optional.of(mockUser));
        when(mockUser.isNotInGame()).thenReturn(false);
        when(mockUser.getCurrentGameId()).thenReturn(gameId);
        when(actorManager.get(gameId)).thenThrow(new GameNotFoundException());

        Optional<ReconnectParticipantOutput> result = useCase.execute(input);

        assertTrue(result.isEmpty());
        verify(mockUser, never()).leaveGame();
        verify(userRepository, never()).save(any());
        verifyNoInteractions(disconnectScheduler);
    }
}