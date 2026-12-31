package com.letraaletra.api.features.items.domain.repository;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ItemRepository {
    void save(Item item);
    Optional<Item> findById(UUID itemId);
    default List<Item> findByIds(Collection<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return List.of();
        }
        return itemIds.stream().distinct().map(this::findById)
                .flatMap(Optional::stream).toList();
    }
    Optional<Item> findByName(String name);
    PageResult<Item> findAll(ItemFilter filter, ItemsPage page);
    void delete(Item item);
}
