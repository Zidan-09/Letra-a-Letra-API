package com.letraaletra.api.features.items.domain.repository;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("ItemRepository/ItemLookup lote Unit Tests")
class ItemRepositoryBatchTest {

    @Test
    @DisplayName("findByIds deve desduplicar e ignorar ausentes")
    void findByIdsShouldDeduplicateAndSkipMissing() {
        ConsumableItem boost = ConsumableItem.create(
                "XP Boost", new PercentageTimedEffect(EffectType.XP_BOOST_PCT, 50, 60));
        ItemRepository repository = new ItemRepository() {
            @Override
            public void save(Item item) {
            }

            @Override
            public Optional<Item> findById(UUID itemId) {
                return itemId.equals(boost.getId()) ? Optional.of(boost) : Optional.empty();
            }

            @Override
            public Optional<Item> findByName(String name) {
                return Optional.empty();
            }

            @Override
            public com.letraaletra.api.shared.domain.pagination.PageResult<Item> findAll(
                    com.letraaletra.api.features.items.domain.catalog.ItemFilter filter,
                    com.letraaletra.api.features.items.domain.catalog.ItemsPage page) {
                return new com.letraaletra.api.shared.domain.pagination.PageResult<>(List.of(), 0, 0, 20, null);
            }

            @Override
            public void delete(Item item) {
            }
        };

        List<Item> result = repository.findByIds(List.of(boost.getId(), boost.getId(), UUID.randomUUID()));

        assertEquals(1, result.size());
        assertEquals(boost.getId(), result.get(0).getId());
        assertTrue(repository.findByIds(List.of()).isEmpty());
    }

    @Test
    @DisplayName("getByIds deve montar mapa por definição")
    void getByIdsShouldBuildMapByDefinition() {
        EquippableItem avatar = EquippableItem.create(
                "Avatar", EquippableContext.PROFILE, EquippableCategory.AVATAR, "/assets/avatar.png");
        ItemLookup lookup = new ItemLookup() {
            @Override
            public Item getById(UUID itemId) {
                return avatar;
            }
        };

        Map<UUID, Item> result = lookup.getByIds(List.of(avatar.getId(), avatar.getId()));

        assertEquals(1, result.size());
        assertTrue(result.containsKey(avatar.getId()));
        assertTrue(lookup.getByIds(List.of()).isEmpty());
    }
}
