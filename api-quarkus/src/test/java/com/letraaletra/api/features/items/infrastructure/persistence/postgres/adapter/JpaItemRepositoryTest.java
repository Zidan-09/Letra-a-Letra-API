package com.letraaletra.api.features.items.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de items: filtros dinamicos
 * preservados; sort com whitelist.
 */
@QuarkusTest
@DisplayName("JpaItemRepository (Quarkus/Postgres)")
class JpaItemRepositoryTest {

    @Inject
    JpaItemRepository repository;

    @Test
    @DisplayName("save consumable/equippable + findById/findByName/getById")
    void saveAndFind_ShouldRoundTrip() {
        String s = suffix();
        Item consumable = ConsumableItem.create("Potion " + s,
                new PercentageTimedEffect(EffectType.XP_BOOST_PCT, 10, 30));
        repository.save(consumable);

        Optional<Item> byId = repository.findById(consumable.getId());
        assertTrue(byId.isPresent());
        assertEquals(consumable.getName(), byId.get().getName());
        assertTrue(repository.findByName(consumable.getName()).isPresent());
        assertEquals(consumable.getId(), repository.getById(consumable.getId()).getId());

        Item equippable = EquippableItem.create("Avatar " + s,
                EquippableContext.PROFILE, EquippableCategory.AVATAR, "/assets/avatar.png");
        repository.save(equippable);
        assertTrue(repository.findById(equippable.getId()).isPresent());
    }

    @Test
    @DisplayName("findAll com filtro + paginacao")
    void findAll_ShouldFilterAndPage() {
        String s = suffix();
        Item item = ConsumableItem.create("Elixir " + s,
                new PercentageTimedEffect(EffectType.COIN_BOOST_PCT, 5, 15));
        repository.save(item);

        // Base compartilhada suja: com >50 itens, o recem-criado nao cai
        // necessariamente na pagina 0 ordenada por nome. Assinar via
        // findByName (round-trip) + metadados/total aqui.
        PageResult<Item> page = repository.findAll(
                new ItemFilter(null, null, null), new ItemsPage(0, 50,
                        SortSpec.by(SortSpec.Order.desc("name"))));
        assertTrue(page.getTotalElements() >= 1);
        assertTrue(repository.findByName(item.getName())
                .map(i -> i.getId().equals(item.getId())).orElse(false));

        PageResult<Item> filtered = repository.findAll(
                new ItemFilter(null, null, true), new ItemsPage(0, 50, SortSpec.by("name")));
        assertTrue(filtered.content().stream().allMatch(i -> i.isAvailable()));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
