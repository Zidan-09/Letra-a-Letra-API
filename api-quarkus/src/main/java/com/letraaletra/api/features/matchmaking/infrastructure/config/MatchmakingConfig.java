package com.letraaletra.api.features.matchmaking.infrastructure.config;

import com.letraaletra.api.features.game.application.input.CancelPreparationInput;
import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.game.application.output.CancelPreparationOutput;
import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.application.usecase.CancelPreparationUseCase;
import com.letraaletra.api.features.game.application.usecase.MarkPlayerReadyUseCase;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.preparation.port.PreparationTimeoutManager;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.features.matchmaking.application.input.ExitMatchmakingQueueInput;
import com.letraaletra.api.features.matchmaking.application.input.JoinMatchmakingInput;
import com.letraaletra.api.features.matchmaking.application.usecase.ExitMatchmakingQueueUseCase;
import com.letraaletra.api.features.matchmaking.application.usecase.JoinMatchmakingQueueUseCase;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code MatchmakingConfig} Spring (Fase 7, onda 4).
 * Mesmos 2 beans, mesmas dependencias, {@code TransactionalUseCase} sem commitOn.
 */
@ApplicationScoped
public class MatchmakingConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<JoinMatchmakingInput, Void> joinMatchmakingQueueUseCase(
            QueueRepository queueRepository,
            UserRepository userRepository
    ) {
        return new TransactionalUseCase<>(
                new JoinMatchmakingQueueUseCase(
                        queueRepository,
                        userRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<MarkPlayerReadyInput, MarkPlayerReadyOutput> markPlayerReadyUseCase(
            ActorManager<Game> actorManager,
            TurnTimeoutManager turnTimeoutManager,
            PreparationTimeoutManager preparationTimeoutManager
    ) {
        return new TransactionalUseCase<>(
                new MarkPlayerReadyUseCase(
                        actorManager,
                        turnTimeoutManager,
                        preparationTimeoutManager
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<CancelPreparationInput, CancelPreparationOutput> cancelPreparationUseCase(
            ActorManager<Game> actorManager,
            UserRepository userRepository
    ) {
        return new TransactionalUseCase<>(
                new CancelPreparationUseCase(
                        actorManager,
                        userRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ExitMatchmakingQueueInput, Void> exitMatchmakingQueueUseCase(
            QueueRepository queueRepository,
            UserRepository userRepository
    ) {
        return new TransactionalUseCase<>(
                new ExitMatchmakingQueueUseCase(
                        queueRepository,
                        userRepository
                ),
                transactions
        );
    }
}
