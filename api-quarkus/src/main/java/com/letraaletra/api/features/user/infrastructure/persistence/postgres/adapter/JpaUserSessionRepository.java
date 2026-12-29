package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.session.UserSession;
import com.letraaletra.api.features.user.domain.session.repository.UserSessionRepository;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserSessionJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserSessionJpaMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.NoResultException;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Port Quarkus (opcao B) de {@code JpaUserSessionRepository} (Spring).
 * {@code @Lock(PESSIMISTIC_WRITE)} vira {@code setLockMode} no EntityManager.
 */
@ApplicationScoped
public class JpaUserSessionRepository implements UserSessionRepository {

    private final EntityManager entityManager;

    @Inject
    public JpaUserSessionRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<UserSession> findByUserId(UUID userId) {
        return entityManager.createQuery(
                        "SELECT s FROM UserSessionJpaEntity s WHERE s.userId = :userId",
                        UserSessionJpaEntity.class)
                .setParameter("userId", userId)
                .getResultStream()
                .findFirst()
                .map(UserSessionJpaMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<UserSession> findByUserIdForUpdate(UUID userId) {
        try {
            UserSessionJpaEntity entity = entityManager.createQuery(
                            "SELECT s FROM UserSessionJpaEntity s WHERE s.userId = :userId",
                            UserSessionJpaEntity.class)
                    .setParameter("userId", userId)
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                    .getSingleResult();
            return Optional.of(UserSessionJpaMapper.toDomain(entity));
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    @Transactional
    public Optional<UserSession> findByTokenHashForUpdate(String tokenHash) {
        try {
            UserSessionJpaEntity entity = entityManager.createQuery(
                            "SELECT s FROM UserSessionJpaEntity s "
                                    + "WHERE s.currentTokenHash = :tokenHash OR s.previousTokenHash = :tokenHash",
                            UserSessionJpaEntity.class)
                    .setParameter("tokenHash", tokenHash)
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                    .getSingleResult();
            return Optional.of(UserSessionJpaMapper.toDomain(entity));
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    @Transactional
    public void save(UserSession session) {
        UserSessionJpaEntity entity = UserSessionJpaMapper.toEntity(session);
        UserSessionJpaEntity managed = entityManager.find(UserSessionJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }
}
