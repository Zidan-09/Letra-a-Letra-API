package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.ban.BanHistory;
import com.letraaletra.api.features.user.domain.ban.repository.BanHistoryRepository;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.BanHistoryJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.BanHistoryJpaMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Port Quarkus (opcao B) de {@code JpaBanHistoryRepository} (Spring). */
@ApplicationScoped
public class JpaBanHistoryRepository implements BanHistoryRepository {

    private final EntityManager entityManager;

    @Inject
    public JpaBanHistoryRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<BanHistory> findById(UUID banHistoryId) {
        return Optional.ofNullable(entityManager.find(BanHistoryJpaEntity.class, banHistoryId))
                .map(BanHistoryJpaMapper::toDomain);
    }

    @Override
    public Optional<BanHistory> findActiveByUserId(UUID userId) {
        return entityManager.createQuery("""
                        SELECT b
                        FROM BanHistoryJpaEntity b
                        WHERE b.userId = :userId
                          AND b.removedAt IS NULL
                          AND (b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)
                        """, BanHistoryJpaEntity.class)
                .setParameter("userId", userId)
                .getResultStream()
                .findFirst()
                .map(BanHistoryJpaMapper::toDomain);
    }

    @Override
    @Transactional
    public void save(BanHistory banHistory) {
        BanHistoryJpaEntity entity = BanHistoryJpaMapper.toEntity(banHistory);
        BanHistoryJpaEntity managed = entityManager.find(BanHistoryJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }
}
