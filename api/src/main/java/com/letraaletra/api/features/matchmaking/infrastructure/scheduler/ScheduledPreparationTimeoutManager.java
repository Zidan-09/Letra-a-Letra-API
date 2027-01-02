package com.letraaletra.api.features.matchmaking.infrastructure.scheduler;

import com.letraaletra.api.features.game.application.input.CancelPreparationInput;
import com.letraaletra.api.features.game.application.output.CancelPreparationOutput;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.preparation.port.PreparationTimeoutManager;
import com.letraaletra.api.features.game.infrastructure.websocket.MatchPreparationNotifier;
import com.letraaletra.api.shared.application.port.OperationContext;
import com.letraaletra.api.shared.application.usecase.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class ScheduledPreparationTimeoutManager implements PreparationTimeoutManager {
    private static final String SOURCE_DETAIL = "PREPARATION_TIMEOUT_SCHEDULER";

    private final UseCase<CancelPreparationInput, CancelPreparationOutput> cancelPreparationUseCase;
    private final MatchPreparationNotifier preparationNotifier;
    private final OperationContext operationContext;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(10);

    private final Map<UUID, ScheduledFuture<?>> timers = new ConcurrentHashMap<>();

    @Override
    public void start(Game game) {
        cancel(game);

        if (game.getPreparation() == null) {
            return;
        }

        long delayMillis = Math.max(0L,
                game.getPreparation().getDeadline().toEpochMilli() - System.currentTimeMillis());

        ScheduledFuture<?> future = scheduler.schedule(
                () -> handleTimeout(game.getId()), delayMillis, TimeUnit.MILLISECONDS);

        timers.put(game.getId(), future);
    }

    @Override
    public void cancel(Game game) {
        if (game == null) {
            return;
        }

        ScheduledFuture<?> future = timers.remove(game.getId());

        if (future != null) {
            future.cancel(false);
        }
    }

    private void handleTimeout(UUID gameId) {
        timers.remove(gameId);

        operationContext.runAsOperation(UUID.randomUUID(), gameId.toString(), () -> {
            CancelPreparationOutput output = cancelPreparationUseCase.execute(new CancelPreparationInput(gameId));

            if (output.canceled()) {
                preparationNotifier.notifyPreparationExpired(output.game());
            }
        });
    }
}
