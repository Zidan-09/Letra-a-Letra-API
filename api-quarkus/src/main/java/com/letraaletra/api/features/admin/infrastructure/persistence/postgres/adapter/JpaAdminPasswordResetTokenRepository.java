package com.letraaletra.api.features.admin.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.admin.domain.AdminPasswordResetToken;
import com.letraaletra.api.features.admin.domain.repository.AdminResetTokenRepository;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminPasswordResetTokenJpaEntity;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.mapper.AdminPasswordResetTokenJpaMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Port Quarkus (opcao B) de {@code JpaAdminPasswordResetTokenRepository} (Spring). */
@ApplicationScoped
public class JpaAdminPasswordResetTokenRepository implements AdminResetTokenRepository {

    private final EntityManager entityManager;

    @Inject
    public JpaAdminPasswordResetTokenRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<AdminPasswordResetToken> findById(UUID id) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT p FROM AdminPasswordResetTokenJpaEntity p WHERE p.id = :id",
                        AdminPasswordResetTokenJpaEntity.class)
                .setParameter("id", id)
                .getResultStream().findFirst()
                .map(AdminPasswordResetTokenJpaMapper::toDomain);
    }

    @Override
    public Optional<AdminPasswordResetToken> findActiveByAdminId(UUID adminId) {
        return entityManager.createQuery("""
                        SELECT p
                        FROM AdminPasswordResetTokenJpaEntity p
                        WHERE p.adminId = :adminId
                          AND p.used = false
                          AND p.expiresAt > CURRENT_TIMESTAMP
                        ORDER BY p.createdAt DESC
                        """, AdminPasswordResetTokenJpaEntity.class)
                .setParameter("adminId", adminId)
                .getResultStream().findFirst()
                .map(AdminPasswordResetTokenJpaMapper::toDomain);
    }

    @Override
    @Transactional
    public void invalidateAllByAdminId(UUID adminId) {
        // Espelha flushAutomatically=true do @Modifying do Spring Data.
        entityManager.flush();
        entityManager.createQuery("""
                        UPDATE AdminPasswordResetTokenJpaEntity p
                        SET p.used = true
                        WHERE p.adminId = :adminId
                          AND p.used = false
                        """)
                .setParameter("adminId", adminId)
                .executeUpdate();
        entityManager.clear();
    }

    @Override
    @Transactional
    public void save(AdminPasswordResetToken adminPasswordResetToken) {
        AdminPasswordResetTokenJpaEntity entity =
                AdminPasswordResetTokenJpaMapper.toEntity(adminPasswordResetToken);
        AdminPasswordResetTokenJpaEntity managed =
                entityManager.find(AdminPasswordResetTokenJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }
}
