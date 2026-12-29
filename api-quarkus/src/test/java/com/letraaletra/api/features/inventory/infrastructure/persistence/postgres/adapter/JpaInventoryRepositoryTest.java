package com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.infrastructure.persistence.postgres.adapter.JpaItemRepository;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de inventory: projecao de
 * interface (Spring Data) vira Tuple -> record; delete bulk com flush/clear.
 */
@QuarkusTest
@DisplayName("JpaInventoryRepository (Quarkus/Postgres)")
class JpaInventoryRepositoryTest {

    @Inject
    JpaInventoryRepository repository;

    @Inject
    JpaUserRepository userRepository;

    @Inject
    JpaItemRepository itemRepository;

    @Test
    @DisplayName("saveItem + findItemsByOwner + deleteItemsByOwner")
    void inventory_ShouldRoundTrip() {
        String s = suffix();
        User owner = User.create("iv" + s.substring(0, 6), "iv" + s + "@t.local", "hash-" + s, null);
        userRepository.save(owner);

        // user_item.item_id tem FK para item_definition: o item precisa existir.
        Item item = ConsumableItem.create("Potion " + s,
                new PercentageTimedEffect(EffectType.XP_BOOST_PCT, 10, 30));
        itemRepository.save(item);
        UUID itemId = item.getId();
        repository.saveItem(owner.getUserId(), UserItem.create(owner.getUserId(), itemId, 3));

        var items = repository.findItemsByOwner(owner.getUserId());
        assertEquals(1, items.size());
        assertEquals(itemId, items.getFirst().getItemId());
        assertEquals(3, items.getFirst().getQuantity());

        repository.deleteItemsByOwner(owner.getUserId());
        assertTrue(repository.findItemsByOwner(owner.getUserId()).isEmpty());
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
