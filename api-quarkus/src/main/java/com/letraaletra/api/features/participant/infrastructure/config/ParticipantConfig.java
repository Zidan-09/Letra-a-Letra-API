package com.letraaletra.api.features.participant.infrastructure.config;

import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.application.port.GameOverFinalizer;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.participant.port.DisconnectScheduler;
import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.game.infrastructure.concurrency.GameActorManager;
import com.letraaletra.api.features.participant.application.input.BanParticipantInput;
import com.letraaletra.api.features.participant.application.input.DisconnectParticipantInput;
import com.letraaletra.api.features.participant.application.input.KickParticipantInput;
import com.letraaletra.api.features.participant.application.input.ReconnectParticipantInput;
import com.letraaletra.api.features.participant.application.input.RemoveDisconnectedParticipantInput;
import com.letraaletra.api.features.participant.application.input.SwapPositionInput;
import com.letraaletra.api.features.participant.application.input.UnbanParticipantInput;
import com.letraaletra.api.features.participant.application.output.BanParticipantOutput;
import com.letraaletra.api.features.participant.application.output.DisconnectParticipantOutput;
import com.letraaletra.api.features.participant.application.output.KickParticipantOutput;
import com.letraaletra.api.features.participant.application.output.ReconnectParticipantOutput;
import com.letraaletra.api.features.participant.application.output.SwapPositionOutput;
import com.letraaletra.api.features.participant.application.output.UnbanParticipantOutput;
import com.letraaletra.api.features.participant.application.usecase.BanParticipantUseCase;
import com.letraaletra.api.features.participant.application.usecase.DisconnectUseCase;
import com.letraaletra.api.features.participant.application.usecase.KickParticipantUseCase;
import com.letraaletra.api.features.participant.application.usecase.ReconnectUseCase;
import com.letraaletra.api.features.participant.application.usecase.RemoveDisconnectedParticipantUseCase;
import com.letraaletra.api.features.participant.application.usecase.SwapRoomPositionUseCase;
import com.letraaletra.api.features.participant.application.usecase.UnbanParticipantUseCase;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

import java.util.Optional;

/** Port Quarkus (CDI {@code @Produces}) do {@code ParticipantConfig} Spring (Fase 7, onda 5). */
@ApplicationScoped
public class ParticipantConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<BanParticipantInput, BanParticipantOutput> banParticipantUseCase(
            UserRepository userRepository,
            GameRepository gameRepository,
            GameActorManager gameActorManager
    ) {
        return new TransactionalUseCase<>(
                new BanParticipantUseCase(
                        userRepository,
                        gameRepository,
                        gameActorManager
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DisconnectParticipantInput, Optional<DisconnectParticipantOutput>> disconnectUseCase(
            GameActorManager gameActorManager,
            DisconnectScheduler disconnectScheduler,
            QueueRepository queueRepository,
            UserRepository userRepository
    ) {
        return new TransactionalUseCase<>(
                new DisconnectUseCase(
                        gameActorManager,
                        disconnectScheduler,
                        queueRepository,
                        userRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<KickParticipantInput, KickParticipantOutput> kickParticipantUseCase(
            GameRepository gameRepository,
            UserRepository userRepository,
            GameActorManager gameActorManager
    ) {
        return new TransactionalUseCase<>(
                new KickParticipantUseCase(
                        gameRepository,
                        userRepository,
                        gameActorManager
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ReconnectParticipantInput, Optional<ReconnectParticipantOutput>> reconnectUseCase(
            ActorManager<Game> actorManager,
            DisconnectScheduler disconnectScheduler,
            UserRepository userRepository,
            QueueRepository queueRepository
    ) {
        return new TransactionalUseCase<>(
                new ReconnectUseCase(
                        actorManager,
                        disconnectScheduler,
                        userRepository,
                        queueRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<SwapPositionInput, SwapPositionOutput> swapRoomPositionUseCase(
            GameActorManager gameActorManager
    ) {
        return new TransactionalUseCase<>(
                new SwapRoomPositionUseCase(gameActorManager),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<UnbanParticipantInput, UnbanParticipantOutput> unbanParticipantUseCase(
            GameActorManager gameActorManager
    ) {
        return new TransactionalUseCase<>(
                new UnbanParticipantUseCase(gameActorManager),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RemoveDisconnectedParticipantInput, Void> removeDisconnectedParticipantUseCase(
            UserRepository userRepository,
            ActorManager<Game> actorManager,
            GameOverFinalizer gameOverFinalizer
    ) {
        return new TransactionalUseCase<>(
                new RemoveDisconnectedParticipantUseCase(
                        userRepository,
                        actorManager,
                        gameOverFinalizer
                ),
                transactions
        );
    }
}
