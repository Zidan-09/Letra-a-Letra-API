package com.letraaletra.api.features.inventory.domain.repository;

import com.letraaletra.api.features.inventory.domain.UserItem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface InventoryRepository {
    List<UserItem> findItemsByOwner(UUID ownerId);

    default Map<UUID, List<UserItem>> findItemsByOwners(Collection<UUID> ownerIds) {
        Map<UUID, List<UserItem>> result = new LinkedHashMap<>();
        if (ownerIds == null || ownerIds.isEmpty()) {
            return result;
        }
        for (UUID ownerId : ownerIds) {
            result.putIfAbsent(ownerId, new ArrayList<>(findItemsByOwner(ownerId)));
        }
        return result;
    }

    void saveItem(UUID ownerId, UserItem item);

    default void saveItems(UUID ownerId, List<UserItem> items) {
        if (items == null) {
            return;
        }
        for (UserItem item : items) {
            saveItem(ownerId, item);
        }
    }

    void deleteItemsByOwner(UUID ownerId);
}
