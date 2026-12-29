package com.letraaletra.api.features.admin.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.admin.domain.AdminPasswordSetupToken;
import com.letraaletra.api.features.admin.domain.repository.AdminTokenRepository;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminSetupPasswordTokenJpaEntity;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.mapper.AdminSetupJpaMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.util.Optional;

/** Port Quarkus (opcao B) de {@code JpaAdminTokenRepository} (Spring). */
@ApplicationScoped
public class JpaAdminTokenRepository implements AdminTokenRepository {

    private final EntityManager entityManager;

    @Inject
    public JpaAdminTokenRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void save(AdminPasswordSetupToken adminPasswordSetupToken) {
        AdminSetupPasswordTokenJpaEntity entity = AdminSetupJpaMapper.toEntity(adminPasswordSetupToken);
        AdminSetupPasswordTokenJpaEntity managed =
                entityManager.find(AdminSetupPasswordTokenJpaEntity.class, entity.getTokenHash());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    @Override
    public Optional<AdminPasswordSetupToken> findByTokenHash(String tokenHash) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT t FROM AdminSetupPasswordTokenJpaEntity t WHERE t.tokenHash = :hash",
                        AdminSetupPasswordTokenJpaEntity.class)
                .setParameter("hash", tokenHash)
                .getResultStream().findFirst()
                .map(AdminSetupJpaMapper::toDomain);
    }
}
