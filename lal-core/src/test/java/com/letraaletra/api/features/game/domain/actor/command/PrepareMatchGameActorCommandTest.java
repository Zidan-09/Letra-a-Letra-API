package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.domain.exception.GameNotPreparingException;
import com.letraaletra.api.features.participant.domain.ParticipantRole;
import com.letraaletra.api.features.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PrepareMatchGameActorCommand")
class PrepareMatchGameActorCommandTest {

    @Mock
    private Board board;

    @Mock
    private User user1;

    @Mock
    private User user2;

    private Game game;

    @BeforeEach
    void setUp() {
        game = Game.create("CODE12", "room", new RoomSettings(true, false), GameType.MATCHMAKING);
        when(user1.getUserId()).thenReturn(UUID.randomUUID());
        lenient().when(user1.getUsername()).thenReturn("user1");
        when(user2.getUserId()).thenReturn(UUID.randomUUID());
        lenient().when(user2.getUsername()).thenReturn("user2");
        game.join(user1, "s1", java.util.List.of());
        game.join(user2, "s2", java.util.List.of());
        game.getParticipants().getParticipants().get(1).changeRole(ParticipantRole.PLAYER);
    }

    @Test
    @DisplayName("prepara em PREPARING sem iniciar turno")
    void shouldPrepareWithoutStarting() {
        Game result = new PrepareMatchGameActorCommand(board).execute(game);

        assertEquals(GameStatus.PREPARING, result.getGameStatus());
        assertNotNull(result.getPreparation());
        assertNotNull(result.getPreparation().getDeadline());
        assertNull(result.getPreparation().getStartedAt());
    }

    @Test
    @DisplayName("segundo prepare deve falhar")
    void shouldFailSecondPrepare() {
        new PrepareMatchGameActorCommand(board).execute(game);

        assertThrows(GameNotPreparingException.class,
                () -> new PrepareMatchGameActorCommand(board).execute(game));
    }
}
