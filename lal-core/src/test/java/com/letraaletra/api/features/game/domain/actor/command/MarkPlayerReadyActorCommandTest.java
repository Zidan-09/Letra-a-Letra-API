package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.actor.result.MarkPlayerReadyResult;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.participant.exception.UserNotInGameException;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.features.participant.domain.ParticipantRole;
import com.letraaletra.api.features.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("MarkPlayerReadyActorCommand (concorrencia/idempotencia)")
class MarkPlayerReadyActorCommandTest {

    @Mock
    private Board board;

    @Mock
    private TurnTimeoutManager turnTimeoutManager;

    private Game game;
    private UUID firstId;
    private UUID secondId;

    @BeforeEach
    void setUp() {
        game = Game.create("CODE12", "room", new RoomSettings(true, false), GameType.MATCHMAKING);
        User user1 = mock(User.class);
        User user2 = mock(User.class);
        firstId = UUID.randomUUID();
        secondId = UUID.randomUUID();
        when(user1.getUserId()).thenReturn(firstId);
        lenient().when(user1.getUsername()).thenReturn("user1");
        when(user2.getUserId()).thenReturn(secondId);
        lenient().when(user2.getUsername()).thenReturn("user2");
        game.join(user1, "s1", List.of());
        game.join(user2, "s2", List.of());
        game.getParticipants().getParticipants().get(1).changeRole(ParticipantRole.PLAYER);
        new PrepareMatchGameActorCommand(board).execute(game);
    }

    @Test
    @DisplayName("primeiro READY nao inicia; segundo inicia uma unica vez")
    void shouldStartOnlyAfterBothReady() {
        MarkPlayerReadyResult first = new MarkPlayerReadyActorCommand(firstId, turnTimeoutManager).execute(game);
        assertTrue(first.newlyReady());
        assertFalse(first.startedNow());
        assertEquals(GameStatus.PREPARING, game.getGameStatus());

        MarkPlayerReadyResult second = new MarkPlayerReadyActorCommand(secondId, turnTimeoutManager).execute(game);
        assertTrue(second.startedNow());
        assertNotNull(second.startAt());
        assertEquals(GameStatus.RUNNING, game.getGameStatus());
        verify(turnTimeoutManager, times(1)).start(game);

        MarkPlayerReadyResult duplicate = new MarkPlayerReadyActorCommand(secondId, turnTimeoutManager).execute(game);
        assertFalse(duplicate.startedNow());
        verify(turnTimeoutManager, times(1)).start(game);
    }

    @Test
    @DisplayName("READY duplicado do mesmo jogador e idempotente")
    void duplicateReadyIsIdempotent() {
        new MarkPlayerReadyActorCommand(firstId, turnTimeoutManager).execute(game);
        MarkPlayerReadyResult again = new MarkPlayerReadyActorCommand(firstId, turnTimeoutManager).execute(game);

        assertFalse(again.newlyReady());
        assertFalse(again.startedNow());
        assertEquals(GameStatus.PREPARING, game.getGameStatus());
    }

    @Test
    @DisplayName("READY de nao participante deve ser rejeitado")
    void readyFromNonParticipantRejected() {
        assertThrows(UserNotInGameException.class,
                () -> new MarkPlayerReadyActorCommand(UUID.randomUUID(), turnTimeoutManager).execute(game));
    }

    @Test
    @DisplayName("READY apos cancelamento e no-op")
    void readyAfterCancelIsNoOp() {
        game.cancelPreparation();

        MarkPlayerReadyResult result = new MarkPlayerReadyActorCommand(firstId, turnTimeoutManager).execute(game);

        assertFalse(result.startedNow());
        assertEquals(GameStatus.CANCELED, game.getGameStatus());
        verify(turnTimeoutManager, never()).start(any());
    }
}
