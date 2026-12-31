package com.letraaletra.api.features.items.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.features.items.domain.exception.ItemNotFoundException;
import com.letraaletra.api.features.items.domain.repository.ItemLookup;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.items.infrastructure.persistence.postgres.entity.ItemJpaEntity;
import com.letraaletra.api.features.items.infrastructure.persistence.postgres.mapper.ItemJpaMapper;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Port Quarkus (opcao B) de {@code JpaItemRepository} (Spring). */
@ApplicationScoped
public class JpaItemRepository implements ItemRepository, ItemLookup {

    private static final Set<String> ALLOWED_SORTS = Set.of("name", "kind", "available", "version");

    private final EntityManager entityManager;

    @Inject
    public JpaItemRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void save(Item item) {
        ItemJpaEntity entity = ItemJpaMapper.toEntity(item);
        ItemJpaEntity managed = entityManager.find(ItemJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    @Override
    public Optional<Item> findById(UUID itemId) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT e FROM ItemJpaEntity e WHERE e.id = :id", ItemJpaEntity.class)
                .setParameter("id", itemId)
                .getResultStream().findFirst()
                .map(ItemJpaMapper::toDomain);
    }

    @Override
    public List<Item> findByIds(java.util.Collection<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return List.of();
        }
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT e FROM ItemJpaEntity e WHERE e.id IN :ids", ItemJpaEntity.class)
                .setParameter("ids", new ArrayList<>(itemIds))
                .getResultList()
                .stream()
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
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT e FROM ItemJpaEntity e WHERE e.name = :name", ItemJpaEntity.class)
                .setParameter("name", name)
                .getResultStream().findFirst()
                .map(ItemJpaMapper::toDomain);
    }

    @Override
    public PageResult<Item> findAll(ItemFilter filter, ItemsPage page) {
        List<String> conditions = new ArrayList<>();
        if (filter.kind() != null) conditions.add("e.kind = :kind");
        if (filter.category() != null) conditions.add("e.category = :category");
        if (filter.available() != null) conditions.add("e.available = :available");
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);

        TypedQuery<ItemJpaEntity> query = entityManager.createQuery(
                "SELECT e FROM ItemJpaEntity e" + where + orderBy(page.sort()), ItemJpaEntity.class);
        TypedQuery<Long> countQuery = entityManager.createQuery(
                "SELECT COUNT(e) FROM ItemJpaEntity e" + where, Long.class);
        bind(query, filter);
        bind(countQuery, filter);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());

        List<Item> content = query.getResultList().stream().map(ItemJpaMapper::toDomain).toList();
        Long total = countQuery.getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total, page.page(), page.size(), page.sort());
    }

    @Override
    @Transactional
    public void delete(Item item) {
        ItemJpaEntity managed = entityManager.find(ItemJpaEntity.class, item.getId());
        if (managed != null) {
            entityManager.remove(managed);
        }
    }

    @Override
    public Item getById(UUID itemId) {
        return findById(itemId).orElseThrow(ItemNotFoundException::new);
    }

    private void bind(TypedQuery<?> query, ItemFilter filter) {
        if (filter.kind() != null) query.setParameter("kind", filter.kind());
        if (filter.category() != null) query.setParameter("category", filter.category());
        if (filter.available() != null) query.setParameter("available", filter.available());
    }

    private String orderBy(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (SortSpec.Order order : sort.getOrders()) {
            if (!ALLOWED_SORTS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
            }
            parts.add("e." + order.getProperty() + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }
}
