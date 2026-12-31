package com.letraaletra.api.features.inventory.infrastructure.cache;

import com.letraaletra.api.features.inventory.application.input.GetUserItemsInput;
import com.letraaletra.api.features.inventory.application.output.GetUserItemsOutput;
import com.letraaletra.api.features.inventory.application.output.UserItemDetails;
import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.items.domain.ItemKind;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.user.infrastructure.cache.UserCacheKeys;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedGetUserItemsUseCase Unit Tests")
class CachedGetUserItemsUseCaseTest {

    private InMemoryCachePort cache;
    private FakeGetUserItems delegate;
    private AtomicReference<Object> caller;
    private CachedGetUserItemsUseCase useCase;

    private UUID ownerId;
    private UserItemDetails avatarDetails;
    private UserItemDetails boostDetails;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        delegate = new FakeGetUserItems();
        caller = new AtomicReference<>();
        useCase = new CachedGetUserItemsUseCase(delegate, cache, caller::get);

        ownerId = UUID.randomUUID();
        EquippableItem avatar = EquippableItem.create(
                "Avatar", EquippableContext.PROFILE, EquippableCategory.AVATAR, "/assets/avatar.png");
        ConsumableItem boost = ConsumableItem.create(
                "XP Boost", new PercentageTimedEffect(EffectType.XP_BOOST_PCT, 50, 60));
        avatarDetails = new UserItemDetails(
                UserItem.restore(ownerId, avatar.getId(), 1, true, LocalDateTime.now(), null), avatar);
        boostDetails = new UserItemDetails(
                UserItem.restore(ownerId, boost.getId(), 3, false, LocalDateTime.now(), null), boost);
        delegate.base = List.of(avatarDetails, boostDetails);
    }

    @Test
    @DisplayName("dono: miss grava lista base e hits aplicam filtros sem chamar o delegate")
    void ownerShouldCacheBaseAndFilterHits() {
        caller.set(ownerId);

        GetUserItemsOutput first = useCase.execute(
                new GetUserItemsInput(ownerId, ItemKind.EQUIPPABLE, null, null, null));

        assertEquals(1, delegate.calls.get());
        assertEquals(1, first.items().size());
        assertEquals(avatarDetails.item().getId(), first.items().get(0).item().getId());
        assertTrue(cache.contains(UserCacheKeys.inventoryKey(ownerId, "0")));

        GetUserItemsOutput equippedOnly = useCase.execute(
                new GetUserItemsInput(ownerId, null, null, null, true));

        assertEquals(1, delegate.calls.get());
        assertEquals(1, equippedOnly.items().size());
        assertEquals(avatarDetails.item().getId(), equippedOnly.items().get(0).item().getId());

        GetUserItemsOutput consumables = useCase.execute(
                new GetUserItemsInput(ownerId, ItemKind.CONSUMABLE, null, null, null));

        assertEquals(1, delegate.calls.get());
        assertEquals(1, consumables.items().size());
        assertEquals(boostDetails.item().getId(), consumables.items().get(0).item().getId());
    }

    @Test
    @DisplayName("outro usuario: nunca le nem grava cache")
    void otherUserShouldNeverUseCache() {
        caller.set(UUID.randomUUID());

        GetUserItemsOutput output = useCase.execute(
                new GetUserItemsInput(ownerId, null, null, null, null));

        assertEquals(2, output.items().size());
        assertEquals(1, delegate.calls.get());
        assertFalse(cache.contains(UserCacheKeys.inventoryKey(ownerId, "0")));
    }

    @Test
    @DisplayName("sem chamador conhecido: delega sem cachear")
    void unknownCallerShouldDelegateUncached() {
        caller.set(null);

        useCase.execute(new GetUserItemsInput(ownerId, null, null, null, null));

        assertEquals(1, delegate.calls.get());
        assertFalse(cache.contains(UserCacheKeys.inventoryKey(ownerId, "0")));
    }

    private static final class FakeGetUserItems implements UseCase<GetUserItemsInput, GetUserItemsOutput> {
        private final AtomicInteger calls = new AtomicInteger();
        private List<UserItemDetails> base = List.of();

        @Override
        public GetUserItemsOutput execute(GetUserItemsInput input) {
            calls.incrementAndGet();
            return new GetUserItemsOutput(base);
        }
    }
}
