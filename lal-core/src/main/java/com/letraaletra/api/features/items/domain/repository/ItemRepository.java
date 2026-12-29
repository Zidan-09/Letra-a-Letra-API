package com.letraaletra.api.features.items.domain.repository;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.Optional;
import java.util.UUID;

public interface ItemRepository {
    void save(Item item);
    Optional<Item> findById(UUID itemId);
    Optional<Item> findByName(String name);
    PageResult<Item> findAll(ItemFilter filter, ItemsPage page);
    void delete(Item item);
}
