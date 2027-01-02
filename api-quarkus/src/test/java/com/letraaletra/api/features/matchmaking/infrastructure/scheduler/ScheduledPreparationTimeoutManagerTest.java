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

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unitario do timeout de preparacao no Quarkus. Sem Mockito (ausente do
 * classpath de testes do modulo): stubs manuais, mesmo padrao de
 * ApiInfoProviderImplTest.
 */
@DisplayName("ScheduledPreparationTimeoutManager (Quarkus)")
class ScheduledPreparationTimeoutManagerTest {

    private FakeCancelUseCase cancelUseCase;
    private FakeNotifier notifier;
    private ScheduledPreparationTimeoutManager manager;

    @BeforeEach
    void setUp() {
        cancelUseCase = new FakeCancelUseCase();
        notifier = new FakeNotifier();
        manager = new ScheduledPreparationTimeoutManager();
        manager.cancelPreparationUseCase = cancelUseCase;
        manager.preparationNotifier = notifier;
        manager.operationContext = new ImmediateOperationContext();
    }

    @Test
    @DisplayName("timeout cancela preparacao e notifica PREPARATION_EXPIRED")
    void shouldCancelAndNotifyOnTimeout() throws Exception {
        Game game = Game.create("CODE1", "default-match", new RoomSettings(true, true), GameType.MATCHMAKING);
        setPreparation(game, Instant.now().minusSeconds(1));
        cancelUseCase.nextOutput = new CancelPreparationOutput(game, true, List.of());

        manager.start(game);

        boolean notified = waitUntil(() -> notifier.expiredCount.get() >= 1, 2000);
        assertTrue(notified, "PREPARATION_EXPIRED deveria ter sido notificado");
        assertEquals(1, cancelUseCase.calls.get());
        assertEquals(game, notifier.lastExpiredGame);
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

        assertEquals(0, cancelUseCase.calls.get());
        assertEquals(0, notifier.expiredCount.get());
    }

    private boolean waitUntil(java.util.function.BooleanSupplier condition, long timeoutMs) throws Exception {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            Thread.sleep(25);
        }
        return condition.getAsBoolean();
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

    private static final class FakeCancelUseCase implements UseCase<CancelPreparationInput, CancelPreparationOutput> {
        final AtomicInteger calls = new AtomicInteger();
        CancelPreparationOutput nextOutput;

        @Override
        public CancelPreparationOutput execute(CancelPreparationInput input) {
            calls.incrementAndGet();
            return nextOutput;
        }
    }

    private static final class FakeNotifier extends MatchPreparationNotifier {
        final AtomicInteger expiredCount = new AtomicInteger();
        final AtomicInteger startedCount = new AtomicInteger();
        volatile Game lastExpiredGame;

        @Override
        public void notifyPreparationExpired(Game game) {
            expiredCount.incrementAndGet();
            lastExpiredGame = game;
        }

        @Override
        public void notifyStarted(Game game, Instant startAt) {
            startedCount.incrementAndGet();
        }
    }

    private static final class ImmediateOperationContext implements OperationContext {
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
    }
}
