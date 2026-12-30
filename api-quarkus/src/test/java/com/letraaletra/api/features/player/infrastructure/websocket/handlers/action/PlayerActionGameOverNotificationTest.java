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
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regressão do bug "partida congela após UNBLOCK+REVEAL que completa a 3ª palavra":
 * o domínio detectava o fim (score >= 3) e fechava a partida, mas só o
 * RevealActionHandler enviava o frame GAME_OVER. Ação que revela via poder
 * (UNBLOCK) terminava o jogo no servidor sem notificar ninguém — o cliente
 * Godot só encerra ao receber GAME_OVER, então a tela travava.
 * O envio foi centralizado em AbstractPlayerActionHandler.afterHandle().
 * Espelho do teste do módulo Spring (api/), adaptado a fakes manuais
 * (api-quarkus não tem Mockito no classpath de teste) e instâncias diretas
 * dos handlers (sem CDI) para rodar sem Docker/Dev Services.
 */
@DisplayName("GAME_OVER centralizado em AbstractPlayerActionHandler (regressão UNBLOCK)")
class PlayerActionGameOverNotificationTest {

    private Game game;
    private Player winner;
    private Player loser;
    private GameOver gameOver;
    private HandledGameOver handledGameOver;
    private UUID winnerId;
    private List<String> socketIds;
    private FakeNotifier notifier;
    private FakeAssembler assembler;
    private RevealActionHandler revealHandler;
    private UnblockActionHandler unblockHandler;

    @BeforeEach
    void setUp() {
        game = Game.create("CODE12", "room", new RoomSettings(true, false), GameType.CUSTOM);

        var winnerUser = UserFactory.createLocal("winner", "winner@test.local", "hash");
        var loserUser = UserFactory.createLocal("loser", "loser@test.local", "hash");
        winnerId = winnerUser.getUserId();
        UUID loserId = loserUser.getUserId();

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

        GameState state = new GameState(UUID.randomUUID(), players, board, Instant.now().plusSeconds(45));
        game.updateGameState(state);

        gameOver = new GameOver(GameOverReasons.SCORE, winner, loser);
        handledGameOver = HandledGameOver.withoutRanking();

        socketIds = game.getParticipants().getParticipants().stream()
                .map(p -> p.getSocketId())
                .sorted()
                .toList();

        notifier = new FakeNotifier();
        assembler = new FakeAssembler();
        revealHandler = new RevealActionHandler();
        unblockHandler = new UnblockActionHandler();
        installFakes(revealHandler);
        installFakes(unblockHandler);
    }

    private void installFakes(AbstractPlayerActionHandler<?> handler) {
        setField(handler, "notifier", notifier);
        setField(handler, "gameResponseAssembler", assembler);
    }

    private void setField(Object target, String name, Object value) {
        try {
            Field f = superclassField(target.getClass(), name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("falha ao injetar fake em " + name, e);
        }
    }

    private static Field superclassField(Class<?> clazz, String name) throws NoSuchFieldException {
        Class<?> c = clazz;
        while (c != null) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private void stubUseCase(AbstractPlayerActionHandler<?> handler, Optional<GameOver> over) {
        PlayerActionOutput output = new PlayerActionOutput(
                game,
                List.of(),
                over,
                over.isPresent() ? handledGameOver : HandledGameOver.withoutRanking()
        );
        UseCase<PlayerActionInput, PlayerActionOutput> fake = input -> output;
        setField(handler, "useCase", fake);
    }

    @Test
    @DisplayName("UNBLOCK que completa a 3ª palavra deve enviar GAME_OVER para todos os participantes")
    void unblockThatFinishesGameShouldNotifyGameOver() {
        stubUseCase(unblockHandler, Optional.of(gameOver));

        var request = new UnblockActionRequest("power-1", new PositionRequest(0, 0));
        var session = new WsSessionContext("sock-winner", winnerId.toString());

        var result = unblockHandler.handle(request, session, game.getId().toString());

        assertNotNull(result);
        assertTrue(result.gameOver().isPresent());
        assertEquals(1, assembler.calls);
        assertEquals(1, notifier.notifyAllCalls.size());
        assertEquals(socketIds, notifier.notifyAllCalls.get(0).socketIds().stream().sorted().toList());
        assertNotNull(notifier.notifyAllCalls.get(0).dto());
    }

    @Test
    @DisplayName("REVEAL que completa a 3ª palavra continua enviando GAME_OVER exatamente uma vez")
    void revealThatFinishesGameShouldNotifyGameOverOnce() {
        stubUseCase(revealHandler, Optional.of(gameOver));

        var request = new RevealActionRequest(new PositionRequest(0, 0));
        var session = new WsSessionContext("sock-winner", winnerId.toString());

        var result = revealHandler.handle(request, session, game.getId().toString());

        assertNotNull(result);
        assertTrue(result.gameOver().isPresent());
        assertEquals(1, assembler.calls);
        assertEquals(1, notifier.notifyAllCalls.size());
    }

    @Test
    @DisplayName("Ação sem game over NÃO deve montar nem enviar GAME_OVER")
    void actionWithoutGameOverShouldNotNotifyGameOver() {
        stubUseCase(unblockHandler, Optional.empty());

        var request = new UnblockActionRequest("power-1", new PositionRequest(0, 0));
        var session = new WsSessionContext("sock-winner", winnerId.toString());

        var result = unblockHandler.handle(request, session, game.getId().toString());

        assertNotNull(result);
        assertTrue(result.gameOver().isEmpty());
        assertEquals(0, assembler.calls);
        assertTrue(notifier.notifyAllCalls.isEmpty());
    }

    @Test
    @DisplayName("Guarda de regressão: nenhum handler de ação mantém afterHandle próprio")
    void noHandlerOverridesAfterHandle() {
        for (Class<?> clazz : List.of(
                RevealActionHandler.class, UnblockActionHandler.class,
                BlindActionHandler.class, BlockActionHandler.class, DetectTrapsActionHandler.class,
                FreezeActionHandler.class, ImmunityActionHandler.class, LanternActionHandler.class,
                SpyActionHandler.class, TrapActionHandler.class, UnfreezeActionHandler.class)) {
            boolean declares = Arrays.stream(clazz.getDeclaredMethods())
                    .anyMatch(m -> m.getName().equals("afterHandle"));
            assertFalse(declares,
                    clazz.getSimpleName() + " não deve sobrescrever afterHandle(); "
                            + "o envio de GAME_OVER é responsabilidade de AbstractPlayerActionHandler");
        }
    }

    private static final class FakeNotifier implements PlayerNotifier {
        record NotifyAllCall(List<String> socketIds, Object dto) {}
        final List<NotifyAllCall> notifyAllCalls = new ArrayList<>();

        @Override
        public void notifyAll(Collection<String> socketIds, Object dto) {
            notifyAllCalls.add(new NotifyAllCall(new ArrayList<>(socketIds), dto));
        }

        @Override
        public void notifyUser(UUID userId, Object dto) {
        }

        @Override
        public void notifyUser(UUID userId, Object dto, UUID eventId) {
        }
    }

    private static final class FakeAssembler implements GameResponseAssembler {
        int calls;
        final WsResponse dto = new WsResponse() {};

        @Override
        public WsResponse assembleGameOver(Game game, GameOver gameOver, HandledGameOver handledGameOver) {
            calls++;
            return dto;
        }
    }
}
