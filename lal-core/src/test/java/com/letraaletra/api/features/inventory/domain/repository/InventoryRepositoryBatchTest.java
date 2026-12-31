package com.letraaletra.api.features.inventory.domain.repository;

import com.letraaletra.api.features.inventory.domain.UserItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("InventoryRepository lote Unit Tests")
class InventoryRepositoryBatchTest {

    @Test
    @DisplayName("findItemsByOwners deve agrupar por dono preservando lista vazia")
    void findItemsByOwnersShouldGroupByOwner() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        InventoryRepository repository = new InventoryRepository() {
            @Override
            public List<UserItem> findItemsByOwner(UUID ownerId) {
                if (ownerId.equals(first)) {
                    return List.of(UserItem.restore(first, itemId, 1, true, LocalDateTime.now(), null));
                }
                return List.of();
            }

            @Override
            public void saveItem(UUID ownerId, UserItem item) {
            }

            @Override
            public void deleteItemsByOwner(UUID ownerId) {
            }
        };

        Map<UUID, List<UserItem>> result = repository.findItemsByOwners(List.of(first, second));

        assertEquals(1, result.get(first).size());
        assertTrue(result.get(second).isEmpty());
    }

    @Test
    @DisplayName("findItemsByOwners com coleção vazia deve retornar mapa vazio")
    void findItemsByOwnersWhenEmptyShouldReturnEmpty() {
        InventoryRepository repository = new InventoryRepository() {
            @Override
            public List<UserItem> findItemsByOwner(UUID ownerId) {
                return List.of();
            }

            @Override
            public void saveItem(UUID ownerId, UserItem item) {
            }

            @Override
            public void deleteItemsByOwner(UUID ownerId) {
            }
        };

        assertTrue(repository.findItemsByOwners(List.of()).isEmpty());
        assertTrue(repository.findItemsByOwners(null).isEmpty());
    }
}
