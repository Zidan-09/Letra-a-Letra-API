package com.letraaletra.api.features.items.domain.repository;

import com.letraaletra.api.features.items.domain.Item;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public interface ItemLookup {

    Item getById(UUID itemId);

    default Map<UUID, Item> getByIds(Collection<UUID> itemIds) {
        Map<UUID, Item> result = new LinkedHashMap<>();
        if (itemIds == null || itemIds.isEmpty()) {
            return result;
        }
        for (UUID itemId : itemIds) {
            result.putIfAbsent(itemId, getById(itemId));
        }
        return result;
    }
}
