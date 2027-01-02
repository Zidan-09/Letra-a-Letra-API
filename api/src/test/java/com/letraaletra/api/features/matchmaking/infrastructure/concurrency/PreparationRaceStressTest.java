package com.letraaletra.api.features.matchmaking.infrastructure.concurrency;

import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.application.usecase.CancelPreparationUseCase;
import com.letraaletra.api.features.game.application.usecase.MarkPlayerReadyUseCase;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.actor.command.CancelPreparationActorCommand;
import com.letraaletra.api.features.game.domain.actor.command.MarkPlayerReadyActorCommand;
import com.letraaletra.api.features.game.domain.actor.command.PrepareMatchGameActorCommand;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.preparation.port.PreparationTimeoutManager;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.features.game.infrastructure.concurrency.GameActor;
import com.letraaletra.api.features.participant.domain.ParticipantRole;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.OperationContext;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Corrida READY x timeout de preparacao (GameActor real)")
class PreparationRaceStressTest {

    @Mock
    private Board board;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TurnTimeoutManager turnTimeoutManager;

    @Mock
    private PreparationTimeoutManager preparationTimeoutManager;

    private ExecutorService executor;
    private GameActor actor;
    private Game game;
    private User user1;
    private User user2;
    private UUID firstId;
    private UUID secondId;
    private MarkPlayerReadyUseCase readyUseCase;
    private CancelPreparationUseCase cancelUseCase;

    @BeforeEach
    void setUp() {
        executor = Executors.newFixedThreadPool(8);

        TransactionalExecutorService transactionExecutor = new TransactionalExecutorService() {
            @Override
            public <T> T execute(Supplier<T> action) {
                return action.get();
            }
        };
        OperationContext operationContext = new OperationContext() {
            @Override
            public Optional<String> currentRequestId() {
                return Optional.empty();
            }

            @Override
            public Optional<UUID> currentOperationId() {
                return Optional.empty();
            }

            @Override
            public Optional<String> currentCorrelationId() {
                return Optional.empty();
            }

            @Override
            public void runAsOperation(UUID operationId, Runnable action) {
                action.run();
            }

            @Override
            public void runAsOperation(UUID operationId, String correlationId, Runnable action) {
                action.run();
            }
        };

        game = Game.create("RACE1", "room", new RoomSettings(true, false), GameType.MATCHMAKING);
        user1 = mock(User.class);
        user2 = mock(User.class);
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

        actor = new GameActor(executor, transactionExecutor, operationContext, game);
        ActorManager<Game> actorManager = new ActorManager<>() {
            @Override
            public void create(UUID id, Game game) {
            }

            @Override
            public com.letraaletra.api.features.game.application.port.Actor get(UUID id) {
                return actor;
            }

            @Override
            public List<com.letraaletra.api.features.game.application.port.Actor> getAllActors() {
                return List.of(actor);
            }

            @Override
            public void remove(UUID id) {
            }

            @Override
            public long count() {
                return 1;
            }
        };
        readyUseCase = new MarkPlayerReadyUseCase(
                actorManager, turnTimeoutManager, preparationTimeoutManager);
        cancelUseCase = new CancelPreparationUseCase(
                actorManager, userRepository);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    @DisplayName("seriacao do ator garante transicao terminal unica sob rajada de READYs e cancels simultaneos")
    void raceBetweenReadyAndTimeoutHasSingleTerminalTransition() throws Exception {
        AtomicInteger startedCount = new AtomicInteger();
        AtomicInteger canceledCount = new AtomicInteger();
        CyclicBarrier startLatch = new CyclicBarrier(5);

        List<Future<?>> futures = new ArrayList<>();
        ExecutorService drivers = Executors.newFixedThreadPool(5);
        try {
            for (int i = 0; i < 2; i++) {
                futures.add(drivers.submit(() -> {
                    await(startLatch);
                    for (int round = 0; round < 25; round++) {
                        var out = readyUseCase.execute(
                                new com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput(
                                        game.getId(), firstId));
                        if (out.startedNow()) {
                            startedCount.incrementAndGet();
                        }
                    }
                    return null;
                }));
                futures.add(drivers.submit(() -> {
                    await(startLatch);
                    for (int round = 0; round < 25; round++) {
                        var out = readyUseCase.execute(
                                new com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput(
                                        game.getId(), secondId));
                        if (out.startedNow()) {
                            startedCount.incrementAndGet();
                        }
                    }
                    return null;
                }));
            }
            futures.add(drivers.submit(() -> {
                await(startLatch);
                for (int round = 0; round < 25; round++) {
                    var out = cancelUseCase.execute(
                            new com.letraaletra.api.features.game.application.input.CancelPreparationInput(game.getId()));
                    if (out.canceled()) {
                        canceledCount.incrementAndGet();
                    }
                }
                return null;
            }));

            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            drivers.shutdownNow();
        }

        GameStatus status = game.getGameStatus();
        assertTrue(status == GameStatus.RUNNING || status == GameStatus.CANCELED,
                "status final deve ser terminal unico, veio " + status);
        assertEquals(1, startedCount.get() + canceledCount.get(),
                "exatamente uma transicao terminal (started=" + startedCount.get()
                        + ", canceled=" + canceledCount.get() + ", status=" + status + ")");

        if (status == GameStatus.RUNNING) {
            assertEquals(1, startedCount.get());
        } else {
            assertEquals(1, canceledCount.get());
        }
    }

    @Test
    @DisplayName("READY tardio apos cancelamento continua no-op mesmo sob concorrencia")
    void lateReadyAfterCancelStaysNoOp() throws Exception {
        cancelUseCase.execute(
                new com.letraaletra.api.features.game.application.input.CancelPreparationInput(game.getId()));
        assertEquals(GameStatus.CANCELED, game.getGameStatus());

        CyclicBarrier startLatch = new CyclicBarrier(4);
        List<CompletableFuture<?>> futures = new CopyOnWriteArrayList<>();
        ExecutorService drivers = Executors.newFixedThreadPool(4);
        try {
            for (int i = 0; i < 4; i++) {
                UUID userId = (i % 2 == 0) ? firstId : secondId;
                futures.add(CompletableFuture.supplyAsync(() -> {
                    await(startLatch);
                    return readyUseCase.execute(
                            new com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput(
                                    game.getId(), userId));
                }, drivers));
            }
            for (CompletableFuture<?> f : futures) {
                var out = (com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput)
                        f.get(30, TimeUnit.SECONDS);
                org.junit.jupiter.api.Assertions.assertFalse(out.startedNow());
            }
        } finally {
            drivers.shutdownNow();
        }

        assertEquals(GameStatus.CANCELED, game.getGameStatus());
        org.mockito.Mockito.verify(turnTimeoutManager, org.mockito.Mockito.never()).start(any());
    }

    @Test
    @DisplayName("cancel concorrente apos start e no-op preservando RUNNING")
    void cancelAfterStartIsNoOp() {
        readyUseCase.execute(
                new com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput(game.getId(), firstId));
        var started = readyUseCase.execute(
                new com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput(game.getId(), secondId));
        assertTrue(started.startedNow());
        assertEquals(GameStatus.RUNNING, game.getGameStatus());

        var canceled = cancelUseCase.execute(
                new com.letraaletra.api.features.game.application.input.CancelPreparationInput(game.getId()));

        assertTrue(!canceled.canceled());
        assertEquals(GameStatus.RUNNING, game.getGameStatus());
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
