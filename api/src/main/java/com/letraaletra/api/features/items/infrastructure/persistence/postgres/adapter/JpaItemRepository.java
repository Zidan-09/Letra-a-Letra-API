package com.letraaletra.api.features.items.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.features.items.domain.exception.ItemNotFoundException;
import com.letraaletra.api.features.items.domain.repository.ItemLookup;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.items.infrastructure.persistence.postgres.jpa.SpringDataItemRepository;
import com.letraaletra.api.features.items.infrastructure.persistence.postgres.mapper.ItemJpaMapper;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.presentation.SpringPaginationMapper;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaItemRepository implements ItemRepository, ItemLookup {
    private final SpringDataItemRepository repository;

    public JpaItemRepository(SpringDataItemRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(Item item) {
        repository.save(ItemJpaMapper.toEntity(item));
    }

    @Override
    public Optional<Item> findById(UUID itemId) {
        return repository.findById(itemId).map(ItemJpaMapper::toDomain);
    }

    @Override
    public java.util.List<Item> findByIds(java.util.Collection<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return java.util.List.of();
        }
        return repository.findAllById(itemIds).stream()
                .map(ItemJpaMapper::toDomain)
                .toList();
    }

    @Override
    public java.util.Map<UUID, Item> getByIds(java.util.Collection<UUID> itemIds) {
        java.util.Map<UUID, Item> result = new java.util.LinkedHashMap<>();
        for (Item item : findByIds(itemIds)) {
            result.put(item.getId(), item);
        }
        if (itemIds != null) {
            for (UUID itemId : itemIds) {
                if (!result.containsKey(itemId)) {
                    throw new ItemNotFoundException();
                }
            }
        }
        return result;
    }

    @Override
    public Optional<Item> findByName(String name) {
        return repository.findByName(name).map(ItemJpaMapper::toDomain);
    }

    @Override
    public PageResult<Item> findAll(ItemFilter filter, ItemsPage page) {
        Pageable pageable = SpringPaginationMapper.toPageable(page.page(), page.size(), page.sort());

        return SpringPaginationMapper.toPageResult(repository.search(filter.kind(), filter.category(), filter.available(), pageable)
                .map(ItemJpaMapper::toDomain));
    }

    @Override
    public void delete(Item item) {
        repository.deleteById(item.getId());
    }

    @Override
    public Item getById(UUID itemId) {
        return repository.findById(itemId).map(ItemJpaMapper::toDomain)
                .orElseThrow(ItemNotFoundException::new);
    }
}
