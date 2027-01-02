package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.actor.result.CancelPreparationResult;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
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
@DisplayName("CancelPreparationActorCommand")
class CancelPreparationActorCommandTest {

    @Mock
    private Board board;

    private Game game;
    private User user1;
    private User user2;

    @BeforeEach
    void setUp() {
        game = Game.create("CODE12", "room", new RoomSettings(true, false), GameType.MATCHMAKING);
        user1 = mock(User.class);
        user2 = mock(User.class);
        when(user1.getUserId()).thenReturn(UUID.randomUUID());
        lenient().when(user1.getUsername()).thenReturn("user1");
        when(user2.getUserId()).thenReturn(UUID.randomUUID());
        lenient().when(user2.getUsername()).thenReturn("user2");
        game.join(user1, "s1", List.of());
        game.join(user2, "s2", List.of());
        game.getParticipants().getParticipants().get(1).changeRole(ParticipantRole.PLAYER);
        new PrepareMatchGameActorCommand(board).execute(game);
    }

    @Test
    @DisplayName("cancela apenas uma vez e libera usuarios")
    void shouldCancelOnlyOnceAndFreeUsers() {
        CancelPreparationResult first = new CancelPreparationActorCommand(List.of(user1, user2)).execute(game);
        assertTrue(first.canceled());
        assertEquals(GameStatus.CANCELED, game.getGameStatus());
        verify(user1, times(1)).leaveGame();
        verify(user2, times(1)).leaveGame();

        CancelPreparationResult second = new CancelPreparationActorCommand(List.of(user1, user2)).execute(game);
        assertFalse(second.canceled());
        verify(user1, times(1)).leaveGame();
    }
}
