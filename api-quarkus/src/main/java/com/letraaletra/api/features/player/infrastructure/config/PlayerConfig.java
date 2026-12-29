package com.letraaletra.api.features.player.infrastructure.config;

import com.letraaletra.api.features.game.application.port.GameOverFinalizer;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.features.game.infrastructure.concurrency.GameActorManager;
import com.letraaletra.api.features.player.application.input.DiscardPowerInput;
import com.letraaletra.api.features.player.application.input.PlayerActionInput;
import com.letraaletra.api.features.player.application.output.DiscardPowerOutput;
import com.letraaletra.api.features.player.application.output.PlayerActionOutput;
import com.letraaletra.api.features.player.application.usecase.DiscardPowerUseCase;
import com.letraaletra.api.features.player.application.usecase.PlayerActionUseCase;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/** Port Quarkus (CDI {@code @Produces}) do {@code PlayerConfig} Spring (Fase 7, onda 5). */
@ApplicationScoped
public class PlayerConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<PlayerActionInput, PlayerActionOutput> playerActionUseCase(
            TurnTimeoutManager turnTimeoutManager,
            GameActorManager gameActorManager,
            GameOverFinalizer gameOverFinalizer
    ) {
        return new TransactionalUseCase<>(
                new PlayerActionUseCase(
                        turnTimeoutManager,
                        gameActorManager,
                        gameOverFinalizer
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DiscardPowerInput, DiscardPowerOutput> discardPowerUseCase(
            GameActorManager gameActorManager,
            TurnTimeoutManager turnTimeoutManager
    ) {
        return new TransactionalUseCase<>(
                new DiscardPowerUseCase(gameActorManager, turnTimeoutManager),
                transactions
        );
    }
}
