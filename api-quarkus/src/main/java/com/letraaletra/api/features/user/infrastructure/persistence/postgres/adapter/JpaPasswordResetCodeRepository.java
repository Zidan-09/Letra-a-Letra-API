package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.reset.PasswordResetCode;
import com.letraaletra.api.features.user.domain.reset.repository.ResetCodeRepository;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.PasswordResetCodeJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.PasswordResetCodeJpaMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Port Quarkus (opcao B) de {@code JpaPasswordResetCodeRepository} (Spring).
 * {@code @Modifying @Query UPDATE} vira {@code executeUpdate} do EntityManager.
 */
@ApplicationScoped
public class JpaPasswordResetCodeRepository implements ResetCodeRepository {

    private final EntityManager entityManager;

    @Inject
    public JpaPasswordResetCodeRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<PasswordResetCode> findById(UUID id) {
        // Leitura sempre do banco: espelha o PC por operacao do Spring Data
        // (sem isso, um PC estendido devolveria estado em memoria apos UPDATEs
        // bulk executados por outra transacao).
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT p FROM PasswordResetCodeJpaEntity p WHERE p.id = :id",
                        PasswordResetCodeJpaEntity.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst()
                .map(PasswordResetCodeJpaMapper::toDomain);
    }

    @Override
    public Optional<PasswordResetCode> findActiveByUserId(UUID userId) {
        return entityManager.createQuery("""
                        SELECT p
                        FROM PasswordResetCodeJpaEntity p
                        WHERE p.userId = :userId
                            AND p.used = false
                            AND p.expiresAt > CURRENT_TIMESTAMP
                        ORDER BY p.createdAt DESC
                        """, PasswordResetCodeJpaEntity.class)
                .setParameter("userId", userId)
                .getResultStream()
                .findFirst()
                .map(PasswordResetCodeJpaMapper::toDomain);
    }

    @Override
    @Transactional
    public void save(PasswordResetCode passwordResetCode) {
        PasswordResetCodeJpaEntity entity = PasswordResetCodeJpaMapper.toEntity(passwordResetCode);
        PasswordResetCodeJpaEntity managed = entityManager.find(PasswordResetCodeJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    @Override
    @Transactional
    public void invalidateAllByUserId(UUID userId) {
        // Espelha o flushAutomatically=true padrao do @Modifying do Spring
        // Data: sem flush/clear, leituras seguintes devolveriam a entidade
        // gerenciada em memoria (used=false) em vez do estado do banco.
        entityManager.flush();
        entityManager.createQuery("""
                        UPDATE PasswordResetCodeJpaEntity p
                        SET p.used = true
                        WHERE p.userId = :userId
                        AND p.used = false
                        """)
                .setParameter("userId", userId)
                .executeUpdate();
        entityManager.clear();
    }
}
