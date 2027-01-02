package com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.actor.command.PrepareMatchGameActorCommand;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.board.generator.BoardGenerator;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.domain.state.GameMode;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response.MatchSuccessResponse;
import com.letraaletra.api.features.participant.domain.ParticipantRole;
import com.letraaletra.api.features.user.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("MatchSuccessMapper (FOUNDED em PREPARING)")
class MatchSuccessMapperTest {

    private User mockUser(UUID userId) {
        User user = mock(User.class);
        lenient().when(user.getUserId()).thenReturn(userId);
        lenient().when(user.getUsername()).thenReturn("user-" + userId.toString().substring(0, 4));
        return user;
    }

    @Test
    @DisplayName("FOUNDED expoe preparationDeadline e turnEndsAt null durante PREPARING")
    void shouldExposeDeadlineWithoutTurnEndsAt() {
        Game game = Game.create("CODE1", "default-match", new RoomSettings(true, true), GameType.MATCHMAKING);
        game.join(mockUser(UUID.randomUUID()), "s1", List.of());
        game.join(mockUser(UUID.randomUUID()), "s2", List.of());
        game.getParticipants().getParticipants().get(1).changeRole(ParticipantRole.PLAYER);

        Board board = BoardGenerator.generate(
                List.of("alpha", "bravo", "charlie", "delta", "echo"), GameMode.NORMAL);
        new PrepareMatchGameActorCommand(board).execute(game);

        assertEquals(GameStatus.PREPARING, game.getGameStatus());

        MatchSuccessResponse response = MatchSuccessMapper.toResponse(game);

        assertEquals(MatchmakingStatus.FOUNDED, response.status());
        assertNull(response.turnEndsAt());
        assertNotNull(response.preparationDeadline());
        assertEquals(game.getId().toString(), response.gameId());
        assertNotNull(response.data());
    }
}
