package com.letraaletra.api.features.inventory.infrastructure.cache;

import com.letraaletra.api.features.inventory.application.input.GetUserItemsInput;
import com.letraaletra.api.features.inventory.application.output.GetUserItemsOutput;
import com.letraaletra.api.features.inventory.application.output.UserItemDetails;
import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.ItemKind;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.user.infrastructure.cache.UserCacheKeys;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Decorador cache-aside do inventario proprio (REDIS_CACHE_PLAN.md Fase 4).
 *
 * <p>Cacheia apenas a lista base (sem filtros) do dono, e somente quando o
 * chamador atual e o proprio dono: a rota {@code GET /user/{userId}/items}
 * (S1, sem checagem de dono no resource) nunca le nem grava o cache,
 * delegando sempre ao caso de uso. Os filtros kind/category/context/
 * equipped sao aplicados depois do hit, com a mesma semantica do
 * {@code GetUserItemsUseCase}. TTL 60 s (§6.5).</p>
 */
public class CachedGetUserItemsUseCase implements UseCase<GetUserItemsInput, GetUserItemsOutput> {

    static final Duration INVENTORY_TTL = Duration.ofSeconds(60);

    private final UseCase<GetUserItemsInput, GetUserItemsOutput> delegate;
    private final CachePort cache;
    private final Supplier<Object> currentCallerId;

    public CachedGetUserItemsUseCase(
            UseCase<GetUserItemsInput, GetUserItemsOutput> delegate,
            CachePort cache,
            Supplier<Object> currentCallerId
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.currentCallerId = Objects.requireNonNull(currentCallerId);
    }

    @Override
    public GetUserItemsOutput execute(GetUserItemsInput input) {
        if (!isOwnInventory(input)) {
            return delegate.execute(input);
        }

        String key = UserCacheKeys.inventoryKey(input.userId(), UserCacheKeys.itemsVersion(cache));
        Optional<List<UserItemSnapshot>> hit = readList(key);
        List<UserItemDetails> base;
        if (hit.isPresent()) {
            base = hit.get().stream().map(UserItemSnapshot::toDetails).toList();
        } else {
            GetUserItemsOutput loaded = delegate.execute(unfiltered(input));
            base = loaded.items();
            boolean onlyOwned = base.stream().allMatch(details -> input.userId().equals(details.owned().getOwnerId()));
            if (onlyOwned) {
                cache.set(key, CacheJson.write(base.stream().map(UserItemSnapshot::fromDetails).toList()), INVENTORY_TTL);
            }
        }
        return new GetUserItemsOutput(applyFilters(base, input));
    }

    private boolean isOwnInventory(GetUserItemsInput input) {
        if (input == null || input.userId() == null) {
            return false;
        }
        Object caller;
        try {
            caller = currentCallerId.get();
        } catch (RuntimeException ex) {
            return false;
        }
        return input.userId().equals(caller);
    }

    private static GetUserItemsInput unfiltered(GetUserItemsInput input) {
        return new GetUserItemsInput(input.userId(), null, null, null, null);
    }

    private static List<UserItemDetails> applyFilters(List<UserItemDetails> base, GetUserItemsInput input) {
        return base.stream()
                .filter(details -> matches(details, input))
                .toList();
    }

    private static boolean matches(UserItemDetails details, GetUserItemsInput input) {
        if (input.kind() != null && kindOf(details.item()) != input.kind()) {
            return false;
        }
        if (input.category() != null && categoryOf(details.item()) != input.category()) {
            return false;
        }
        if (input.context() != null && contextOf(details.item()) != input.context()) {
            return false;
        }
        return input.equipped() == null || details.owned().isEquipped() == input.equipped();
    }

    private static ItemKind kindOf(Item item) {
        return item instanceof ConsumableItem ? ItemKind.CONSUMABLE : ItemKind.EQUIPPABLE;
    }

    private static EquippableCategory categoryOf(Item item) {
        return item instanceof EquippableItem equippable ? equippable.getCategory() : null;
    }

    private static EquippableContext contextOf(Item item) {
        return item instanceof EquippableItem equippable ? equippable.getContext() : null;
    }

    private Optional<List<UserItemSnapshot>> readList(String key) {
        try {
            return cache.get(key).map(json -> List.of(CacheJson.read(json, UserItemSnapshot[].class)));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
