package com.letraaletra.api.features.matchmaking.infrastructure.config;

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
