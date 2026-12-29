package com.letraaletra.api.features.game.infrastructure.config;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.game.application.input.CreateGameInput;
import com.letraaletra.api.features.game.application.input.FindActiveGameByRoomNameInput;
import com.letraaletra.api.features.game.application.input.FindByCodeInput;
import com.letraaletra.api.features.game.application.input.GetActiveGamesInput;
import com.letraaletra.api.features.game.application.input.GetGamesInput;
import com.letraaletra.api.features.game.application.input.GetPublicGamesInput;
import com.letraaletra.api.features.game.application.input.JoinGameInput;
import com.letraaletra.api.features.game.application.input.LeftGameInput;
import com.letraaletra.api.features.game.application.input.StartGameInput;
import com.letraaletra.api.features.game.application.output.CreateGameOutput;
import com.letraaletra.api.features.game.application.output.FindActiveGameByRoomNameOutput;
import com.letraaletra.api.features.game.application.output.FindByCodeOutput;
import com.letraaletra.api.features.game.application.output.GetActiveGamesOutput;
import com.letraaletra.api.features.game.application.output.GetGamesOutput;
import com.letraaletra.api.features.game.application.output.GetPublicGamesOutput;
import com.letraaletra.api.features.game.application.output.JoinGameOutput;
import com.letraaletra.api.features.game.application.output.LeftGameOutput;
import com.letraaletra.api.features.game.application.output.StartGameOutput;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.application.port.GameOverFinalizer;
import com.letraaletra.api.features.game.application.port.GameQueryService;
import com.letraaletra.api.features.game.application.port.RoomCodeService;
import com.letraaletra.api.features.game.application.port.SelectThemeService;
import com.letraaletra.api.features.game.application.usecase.CreateGameUseCase;
import com.letraaletra.api.features.game.application.usecase.FindActiveGameByRoomNameUseCase;
import com.letraaletra.api.features.game.application.usecase.FindByCodeUseCase;
import com.letraaletra.api.features.game.application.usecase.GetActiveGamesUseCase;
import com.letraaletra.api.features.game.application.usecase.GetGamesUseCase;
import com.letraaletra.api.features.game.application.usecase.GetPublicGamesUseCase;
import com.letraaletra.api.features.game.application.usecase.JoinGameUseCase;
import com.letraaletra.api.features.game.application.usecase.LeftGameUseCase;
import com.letraaletra.api.features.game.application.usecase.StartGameUseCase;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.game.domain.room.port.RoomTimeoutManager;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.features.game.infrastructure.concurrency.GameActorManager;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code GameConfig} Spring (Fase 7, onda 5).
 * Mesmos beans/depenencias; o bean gameResponseAssembler vira o bean
 * {@code GameResponseAssemblerService} @ApplicationScoped direto.
 */
@ApplicationScoped
public class GameConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<CreateGameInput, CreateGameOutput> createGameUseCase(
            UserRepository userRepository,
            GameRepository gameRepository,
            ActorManager<Game> actorManager,
            RoomTimeoutManager roomTimeoutManager,
            RoomCodeService roomCodeService,
            InventoryRepository inventoryRepository,
            ItemRepository itemRepository
    ) {
        return new TransactionalUseCase<>(
                new CreateGameUseCase(
                        userRepository,
                        gameRepository,
                        actorManager,
                        roomTimeoutManager,
                        roomCodeService,
                        inventoryRepository,
                        itemRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindByCodeInput, FindByCodeOutput> findByCodeUseCase(
            GameQueryService gameQueryService
    ) {
        return new TransactionalUseCase<>(
                new FindByCodeUseCase(gameQueryService),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetPublicGamesInput, GetPublicGamesOutput> getPublicGamesUseCase(
            GameQueryService gameQueryService
    ) {
        return new TransactionalUseCase<>(
                new GetPublicGamesUseCase(gameQueryService),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<JoinGameInput, JoinGameOutput> joinGameUseCase(
            UserRepository userRepository,
            ActorManager<Game> actorManager,
            InventoryRepository inventoryRepository,
            ItemRepository itemRepository
    ) {
        return new TransactionalUseCase<>(
                new JoinGameUseCase(userRepository, actorManager, inventoryRepository, itemRepository),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<LeftGameInput, LeftGameOutput> leftGameUseCase(
            GameActorManager gameActorManager,
            UserRepository userRepository,
            GameOverFinalizer gameOverFinalizer
    ) {
        return new TransactionalUseCase<>(
                new LeftGameUseCase(
                        gameActorManager,
                        userRepository,
                        gameOverFinalizer
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<StartGameInput, StartGameOutput> startGameUseCase(
            GameRepository gameRepository,
            RoomTimeoutManager roomTimeoutManager,
            SelectThemeService themeService,
            TurnTimeoutManager turnTimeoutManager,
            GameActorManager gameActorManager,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new StartGameUseCase(
                        gameRepository,
                        roomTimeoutManager,
                        themeService,
                        turnTimeoutManager,
                        gameActorManager,
                        auditRecorder
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetGamesInput, GetGamesOutput> getGamesUseCase(
            GameRepository gameRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetGamesUseCase(
                        gameRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetActiveGamesInput, GetActiveGamesOutput> getActiveGamesUseCase(
            GameQueryService gameQueryService,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetActiveGamesUseCase(
                        gameQueryService,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindActiveGameByRoomNameInput, FindActiveGameByRoomNameOutput> findActiveGameByRoomNameUseCase(
            GameQueryService gameQueryService
    ) {
        return new TransactionalUseCase<>(
                new FindActiveGameByRoomNameUseCase(
                        gameQueryService
                ),
                transactions
        );
    }
}
