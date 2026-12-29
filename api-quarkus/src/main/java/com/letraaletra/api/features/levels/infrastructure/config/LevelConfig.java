package com.letraaletra.api.features.levels.infrastructure.config;

import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.levels.application.input.CreateLevelInput;
import com.letraaletra.api.features.levels.application.input.FindLevelByValueInput;
import com.letraaletra.api.features.levels.application.input.FindLevelInput;
import com.letraaletra.api.features.levels.application.input.GetLevelsInput;
import com.letraaletra.api.features.levels.application.input.UpdateLevelInput;
import com.letraaletra.api.features.levels.application.output.CreateLevelOutput;
import com.letraaletra.api.features.levels.application.output.FindLevelByValueOutput;
import com.letraaletra.api.features.levels.application.output.FindLevelOutput;
import com.letraaletra.api.features.levels.application.output.GetLevelsOutput;
import com.letraaletra.api.features.levels.application.output.UpdateLevelOutput;
import com.letraaletra.api.features.levels.application.usecase.CreateLevelUseCase;
import com.letraaletra.api.features.levels.application.usecase.FindLevelByValueUseCase;
import com.letraaletra.api.features.levels.application.usecase.FindLevelUseCase;
import com.letraaletra.api.features.levels.application.usecase.GetLevelsUseCase;
import com.letraaletra.api.features.levels.application.usecase.UpdateLevelUseCase;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.features.reward.application.port.RewardFactory;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code LevelConfig} Spring (Fase 7, onda 3).
 * Mesmos 5 beans; {@code updateLevelUseCase} sem {@code RewardFactory}, como no Spring.
 */
@ApplicationScoped
public class LevelConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<CreateLevelInput, CreateLevelOutput> createLevelUseCase(
            LevelRepository levelRepository,
            AdminChecker adminChecker,
            RewardFactory rewardFactory
    ) {
        return new TransactionalUseCase<>(
                new CreateLevelUseCase(
                        levelRepository,
                        adminChecker,
                        rewardFactory
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetLevelsInput, GetLevelsOutput> getLevelsUseCase(
            LevelRepository levelRepository
    ) {
        return new TransactionalUseCase<>(
                new GetLevelsUseCase(
                        levelRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindLevelInput, FindLevelOutput> findLevelUseCase(
            LevelRepository levelRepository
    ) {
        return new TransactionalUseCase<>(
                new FindLevelUseCase(
                        levelRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<UpdateLevelInput, UpdateLevelOutput> updateLevelUseCase(
            LevelRepository levelRepository,
            ItemRepository itemRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new UpdateLevelUseCase(
                        levelRepository,
                        itemRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindLevelByValueInput, FindLevelByValueOutput> findLevelByValueUseCase(
            LevelRepository levelRepository
    ) {
        return new TransactionalUseCase<>(
                new FindLevelByValueUseCase(
                        levelRepository
                ),
                transactions
        );
    }
}
