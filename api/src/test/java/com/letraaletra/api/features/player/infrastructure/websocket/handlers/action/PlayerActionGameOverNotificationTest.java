package com.letraaletra.api.features.player.infrastructure.websocket.handlers.action;

import com.letraaletra.api.features.game.application.output.HandledGameOver;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameOver;
import com.letraaletra.api.features.game.domain.GameOverReasons;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.board.cell.Cell;
import com.letraaletra.api.features.game.domain.board.position.Position;
import com.letraaletra.api.features.game.domain.board.word.Word;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.domain.state.GameMode;
import com.letraaletra.api.features.game.domain.state.GameState;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.PositionRequest;
import com.letraaletra.api.features.game.infrastructure.websocket.assembler.GameResponseAssembler;
import com.letraaletra.api.features.player.application.input.PlayerActionInput;
import com.letraaletra.api.features.player.application.output.PlayerActionOutput;
import com.letraaletra.api.features.player.application.port.PlayerNotifier;
import com.letraaletra.api.features.player.domain.Player;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.RevealActionRequest;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.UnblockActionRequest;
import com.letraaletra.api.features.user.domain.UserFactory;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regressão do bug "partida congela após UNBLOCK+REVEAL que completa a 3ª palavra":
 * o domínio detectava o fim (score >= 3) e fechava a partida, mas só o
 * RevealActionHandler enviava o frame GAME_OVER. Ação que revela via poder
 * (UNBLOCK) terminava o jogo no servidor sem notificar ninguém — o cliente
 * Godot só encerra ao receber GAME_OVER, então a tela travava.
 * O envio foi centralizado em AbstractPlayerActionHandler.afterHandle().
 */
@ExtendWith(MockitoExtension.class)
class PlayerActionGameOverNotificationTest {

    @Mock
    private UseCase<PlayerActionInput, PlayerActionOutput> useCase;

    @Mock
    private PlayerNotifier notifier;

    @Mock
    private GameResponseAssembler gameResponseAssembler;

    @Mock
    private WebSocketSession session;

    private Game game;
    private GameState state;
    private Player winner;
    private Player loser;
    private GameOver gameOver;
    private HandledGameOver handledGameOver;
    private UUID winnerId;
    private UUID loserId;
    private List<String> socketIds;

    @BeforeEach
    void setUp() {
        game = Game.create("CODE12", "room", new RoomSettings(true, false), GameType.CUSTOM);

        var winnerUser = UserFactory.createLocal("winner", "winner@test.local", "hash");
        var loserUser = UserFactory.createLocal("loser", "loser@test.local", "hash");
        winnerId = winnerUser.getUserId();
        loserId = loserUser.getUserId();

        game.join(winnerUser, "sock-winner", List.of());
        game.join(loserUser, "sock-loser", List.of());

        winner = Player.create(winnerId, "winner");
        loser = Player.create(loserId, "loser");

        Cell[][] grid = {
                {new Cell('A', new Position(0, 0), null), new Cell('B', new Position(0, 1), null)},
                {new Cell('C', new Position(1, 0), null), new Cell('D', new Position(1, 1), null)}
        };
        Board board = new Board(grid, new Word[0], GameMode.NORMAL);

        Map<UUID, Player> players = new LinkedHashMap<>();
        players.put(winnerId, winner);
        players.put(loserId, loser);

        state = new GameState(UUID.randomUUID(), players, board, Instant.now().plusSeconds(45));
        game.updateGameState(state);

        gameOver = new GameOver(GameOverReasons.SCORE, winner, loser);
        handledGameOver = HandledGameOver.withoutRanking();

        socketIds = game.getParticipants().getParticipants().stream()
                .map(p -> p.getSocketId())
                .sorted()
                .toList();

        lenient().when(session.getAttributes()).thenReturn(Map.of("userId", winnerId.toString()));
    }

    private void stubUseCaseReturning(Optional<GameOver> over) {
        PlayerActionOutput output = new PlayerActionOutput(
                game,
                List.of(),
                over,
                over.isPresent() ? handledGameOver : HandledGameOver.withoutRanking()
        );
        when(useCase.execute(any(PlayerActionInput.class))).thenReturn(output);
    }

    @Test
    @DisplayName("UNBLOCK que completa a 3ª palavra deve enviar GAME_OVER para todos os participantes")
    void unblockThatFinishesGameShouldNotifyGameOver() {
        stubUseCaseReturning(Optional.of(gameOver));

        WsResponse dto = org.mockito.Mockito.mock(WsResponse.class);
        when(gameResponseAssembler.assembleGameOver(eq(game), eq(gameOver), eq(handledGameOver))).thenReturn(dto);

        UnblockActionHandler handler = new UnblockActionHandler(useCase, notifier, gameResponseAssembler);
        UnblockActionRequest request = new UnblockActionRequest("power-1", new PositionRequest(0, 0));

        handler.handle(request, session, game.getId().toString());

        verify(gameResponseAssembler, times(1)).assembleGameOver(eq(game), eq(gameOver), eq(handledGameOver));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<String>> captor = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(notifier, times(1)).notifyAll(captor.capture(), eq(dto));
        assertEquals(socketIds, captor.getValue().stream().sorted().toList());
    }

    @Test
    @DisplayName("REVEAL que completa a 3ª palavra continua enviando GAME_OVER exatamente uma vez")
    void revealThatFinishesGameShouldNotifyGameOverOnce() {
        stubUseCaseReturning(Optional.of(gameOver));

        WsResponse dto = org.mockito.Mockito.mock(WsResponse.class);
        when(gameResponseAssembler.assembleGameOver(eq(game), eq(gameOver), eq(handledGameOver))).thenReturn(dto);

        RevealActionHandler handler = new RevealActionHandler(useCase, notifier, gameResponseAssembler);
        RevealActionRequest request = new RevealActionRequest(new PositionRequest(0, 0));

        handler.handle(request, session, game.getId().toString());

        verify(gameResponseAssembler, times(1)).assembleGameOver(eq(game), eq(gameOver), eq(handledGameOver));
        verify(notifier, times(1)).notifyAll(any(), eq(dto));
    }

    @Test
    @DisplayName("Ação sem game over NÃO deve montar nem enviar GAME_OVER")
    void actionWithoutGameOverShouldNotNotifyGameOver() {
        stubUseCaseReturning(Optional.empty());

        UnblockActionHandler handler = new UnblockActionHandler(useCase, notifier, gameResponseAssembler);
        UnblockActionRequest request = new UnblockActionRequest("power-1", new PositionRequest(0, 0));

        var result = handler.handle(request, session, game.getId().toString());

        assertNotNull(result);
        assertTrue(result.gameOver().isEmpty());
        verify(gameResponseAssembler, never()).assembleGameOver(any(), any(), any());
        verify(notifier, never()).notifyAll(any(), any());
    }

    @Test
    @DisplayName("Guarda de regressão: nenhum handler de ação mantém afterHandle próprio")
    void noHandlerOverridesAfterHandle() {
        for (Class<?> clazz : List.of(
                BlindActionHandler.class, BlockActionHandler.class, DetectTrapsActionHandler.class,
                FreezeActionHandler.class, ImmunityActionHandler.class, LanternActionHandler.class,
                RevealActionHandler.class, SpyActionHandler.class, TrapActionHandler.class,
                UnblockActionHandler.class, UnfreezeActionHandler.class)) {
            assertDeclaresNoAfterHandle(clazz);
        }
    }

    private void assertDeclaresNoAfterHandle(Class<?> clazz) {
        boolean declares = java.util.Arrays.stream(clazz.getDeclaredMethods())
                .anyMatch(m -> m.getName().equals("afterHandle"));
        assertFalse(declares,
                clazz.getSimpleName() + " não deve sobrescrever afterHandle(); "
                        + "o envio de GAME_OVER é responsabilidade de AbstractPlayerActionHandler");
    }
}
