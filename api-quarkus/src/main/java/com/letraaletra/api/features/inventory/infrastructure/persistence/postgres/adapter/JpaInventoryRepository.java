package com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.entity.UserItemId;
import com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.entity.UserItemJpaEntity;
import com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.mapper.UserItemJpaMapper;
import com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.projection.UserItemProjection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Port Quarkus (opcao B) de {@code JpaInventoryRepository} (Spring).
 * A projecao de interface do Spring Data vira Tuple + record (UserItemJpaMapper intacto).
 */
@ApplicationScoped
public class JpaInventoryRepository implements InventoryRepository {

    private final EntityManager entityManager;

    @Inject
    public JpaInventoryRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<UserItem> findItemsByOwner(UUID ownerId) {
        return entityManager.createQuery("""
                        SELECT i.userItemId.userId AS userId,
                            i.userItemId.itemId AS itemId,
                            i.quantity AS quantity,
                            i.equipped AS equipped,
                            i.acquiredAt AS acquiredAt,
                            i.expiresAt AS expiresAt
                        FROM UserItemJpaEntity i
                        WHERE i.userItemId.userId = :ownerId
                        """, Object[].class)
                .setParameter("ownerId", ownerId)
                .getResultList()
                .stream()
                .map(this::toProjection)
                .map(UserItemJpaMapper::toDomain)
                .toList();
    }

    @Override
    public java.util.Map<UUID, List<UserItem>> findItemsByOwners(java.util.Collection<UUID> ownerIds) {
        java.util.Map<UUID, List<UserItem>> result = new java.util.LinkedHashMap<>();
        if (ownerIds == null || ownerIds.isEmpty()) {
            return result;
        }
        for (UUID ownerId : ownerIds) {
            result.putIfAbsent(ownerId, new java.util.ArrayList<>());
        }
        List<Object[]> rows = entityManager.createQuery("""
                        SELECT i.userItemId.userId AS userId,
                            i.userItemId.itemId AS itemId,
                            i.quantity AS quantity,
                            i.equipped AS equipped,
                            i.acquiredAt AS acquiredAt,
                            i.expiresAt AS expiresAt
                        FROM UserItemJpaEntity i
                        WHERE i.userItemId.userId IN :ownerIds
                        """, Object[].class)
                .setParameter("ownerIds", new java.util.ArrayList<>(ownerIds))
                .getResultList();
        for (Object[] row : rows) {
            UserItemProjection projection = toProjection(row);
            result.computeIfAbsent(projection.getUserId(), ignored -> new java.util.ArrayList<>())
                    .add(UserItemJpaMapper.toDomain(projection));
        }
        return result;
    }

    @Override
    @Transactional
    public void saveItems(UUID ownerId, List<UserItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        for (UserItem item : items) {
            UserItemJpaEntity entity = UserItemJpaMapper.toEntity(ownerId, item);
            UserItemJpaEntity managed = entityManager.find(UserItemJpaEntity.class, entity.getUserItemId());
            if (managed == null) {
                entityManager.persist(entity);
            } else {
                entityManager.merge(entity);
            }
        }
    }

    @Override
    @Transactional
    public void saveItem(UUID ownerId, UserItem item) {
        UserItemJpaEntity entity = UserItemJpaMapper.toEntity(ownerId, item);
        UserItemJpaEntity managed = entityManager.find(UserItemJpaEntity.class, entity.getUserItemId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    @Override
    @Transactional
    public void deleteItemsByOwner(UUID ownerId) {
        // Espelha flushAutomatically=true do @Modifying do Spring Data.
        entityManager.flush();
        entityManager.createQuery("""
                        DELETE FROM UserItemJpaEntity i
                            WHERE i.userItemId.userId = :ownerId
                        """)
                .setParameter("ownerId", ownerId)
                .executeUpdate();
        entityManager.clear();
    }

    private UserItemProjection toProjection(Object[] row) {
        return new UserItemProjectionRecord(
                (UUID) row[0],
                (UUID) row[1],
                ((Number) row[2]).intValue(),
                (Boolean) row[3],
                (LocalDateTime) row[4],
                (LocalDateTime) row[5]);
    }

    private record UserItemProjectionRecord(
            UUID userId,
            UUID itemId,
            int quantity,
            boolean equipped,
            LocalDateTime acquiredAt,
            LocalDateTime expiresAt
    ) implements UserItemProjection {
        @Override public UUID getUserId() { return userId; }
        @Override public UUID getItemId() { return itemId; }
        @Override public int getQuantity() { return quantity; }
        @Override public boolean isEquipped() { return equipped; }
        @Override public LocalDateTime getAcquiredAt() { return acquiredAt; }
        @Override public LocalDateTime getExpiresAt() { return expiresAt; }
    }

    // Referencia mantida para o id composto (paridade estrutural com o Spring).
    @SuppressWarnings("unused")
    private static UserItemId userItemId(UUID ownerId, UUID itemId) {
        UserItemId id = new UserItemId();
        id.setUserId(ownerId);
        id.setItemId(itemId);
        return id;
    }
}
