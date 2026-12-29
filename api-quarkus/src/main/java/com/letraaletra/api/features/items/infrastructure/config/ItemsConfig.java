package com.letraaletra.api.features.items.infrastructure.config;

import com.letraaletra.api.features.items.application.input.CreateItemInput;
import com.letraaletra.api.features.items.application.input.DeleteItemInput;
import com.letraaletra.api.features.items.application.input.DisableItemInput;
import com.letraaletra.api.features.items.application.input.EnableItemInput;
import com.letraaletra.api.features.items.application.input.GetItemInput;
import com.letraaletra.api.features.items.application.input.ListItemsInput;
import com.letraaletra.api.features.items.application.input.UpdateItemInput;
import com.letraaletra.api.features.items.application.output.CreateItemOutput;
import com.letraaletra.api.features.items.application.output.DeleteItemOutput;
import com.letraaletra.api.features.items.application.output.DisableItemOutput;
import com.letraaletra.api.features.items.application.output.EnableItemOutput;
import com.letraaletra.api.features.items.application.output.GetItemOutput;
import com.letraaletra.api.features.items.application.output.ListItemsOutput;
import com.letraaletra.api.features.items.application.output.UpdateItemOutput;
import com.letraaletra.api.features.items.application.port.ItemImageConverter;
import com.letraaletra.api.features.items.application.usecase.CreateItemUseCase;
import com.letraaletra.api.features.items.application.usecase.DeleteItemUseCase;
import com.letraaletra.api.features.items.application.usecase.DisableItemUseCase;
import com.letraaletra.api.features.items.application.usecase.EnableItemUseCase;
import com.letraaletra.api.features.items.application.usecase.GetItemUseCase;
import com.letraaletra.api.features.items.application.usecase.ListItemsUseCase;
import com.letraaletra.api.features.items.application.usecase.UpdateItemUseCase;
import com.letraaletra.api.features.items.domain.repository.ItemAssetStorage;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code ItemsConfig} Spring (Fase 7, onda 3).
 * Mesmos 7 beans; enable/disable mantem a ordem de construtor invertida
 * ({@code AdminChecker, ItemRepository}).
 */
@ApplicationScoped
public class ItemsConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<CreateItemInput, CreateItemOutput> createItemUseCase(
            ItemRepository itemRepository,
            ItemAssetStorage assetStorage,
            ItemImageConverter imageConverter,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new CreateItemUseCase(
                        itemRepository,
                        assetStorage,
                        imageConverter,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<UpdateItemInput, UpdateItemOutput> updateItemUseCase(
            ItemRepository itemRepository,
            ItemAssetStorage assetStorage,
            ItemImageConverter imageConverter,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new UpdateItemUseCase(
                        itemRepository,
                        assetStorage,
                        imageConverter,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetItemInput, GetItemOutput> getItemUseCase(
            ItemRepository itemRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetItemUseCase(
                        itemRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ListItemsInput, ListItemsOutput> listItemsUseCase(
            ItemRepository itemRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new ListItemsUseCase(
                        itemRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DeleteItemInput, DeleteItemOutput> deleteItemUseCase(
            ItemRepository itemRepository,
            ItemAssetStorage assetStorage,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new DeleteItemUseCase(
                        itemRepository,
                        assetStorage,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<EnableItemInput, EnableItemOutput> enableItemUseCase(
            ItemRepository itemRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new EnableItemUseCase(
                        adminChecker,
                        itemRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DisableItemInput, DisableItemOutput> disableItemUseCase(
            ItemRepository itemRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new DisableItemUseCase(
                        adminChecker,
                        itemRepository
                ),
                transactions
        );
    }
}
