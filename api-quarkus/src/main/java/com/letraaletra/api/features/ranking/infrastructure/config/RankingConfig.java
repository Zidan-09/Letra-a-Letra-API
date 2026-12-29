package com.letraaletra.api.features.ranking.infrastructure.config;

import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import com.letraaletra.api.features.ranking.application.input.ExitRankingQueueInput;
import com.letraaletra.api.features.ranking.application.input.JoinRankingInput;
import com.letraaletra.api.features.ranking.application.usecase.ExitRankingQueueUseCase;
import com.letraaletra.api.features.ranking.application.usecase.JoinRankingUseCase;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code RankingConfig} Spring (Fase 7, onda 4).
 * Mesmos 2 beans, mesmas dependencias, {@code TransactionalUseCase} sem commitOn.
 */
@ApplicationScoped
public class RankingConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<JoinRankingInput, Void> joinRankingUseCase(
            QueueRepository queueRepository,
            UserRepository userRepository
    ) {
        return new TransactionalUseCase<>(
                new JoinRankingUseCase(
                        queueRepository,
                        userRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ExitRankingQueueInput, Void> exitRankingQueueUseCase(
            QueueRepository queueRepository,
            UserRepository userRepository
    ) {
        return new TransactionalUseCase<>(
                new ExitRankingQueueUseCase(
                        queueRepository,
                        userRepository
                ),
                transactions
        );
    }
}
