package com.letraaletra.api.features.transaction.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.transaction.domain.OperationType;
import com.letraaletra.api.features.transaction.domain.Transaction;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionReason;
import com.letraaletra.api.features.transaction.domain.TransactionsPage;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.features.transaction.infrastructure.persistence.postgres.entity.TransactionJpaEntity;
import com.letraaletra.api.features.transaction.infrastructure.persistence.postgres.mapper.TransactionMapper;
import com.letraaletra.api.features.transaction.infrastructure.persistence.postgres.projection.TransactionProjection;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.Tuple;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaTransactionRepository} (Spring).
 * JPQL FIND_DETAILS preservada; projecao de interface vira Tuple -> record.
 */
@ApplicationScoped
public class JpaTransactionRepository implements TransactionRepository {

    private static final Set<String> ALLOWED_SORTS = Set.of(
            "transactionDate", "createdAt", "amount", "coinType", "operation", "reason");

    private static final String FIND_DETAILS = """
        SELECT
            t.transactionId AS transactionId,
            t.userId AS userId,
            u.username AS username,

            t.coinType AS coinType,
            t.amount AS amount,
            t.balanceBefore AS balanceBefore,
            t.balanceAfter AS balanceAfter,

            t.operation AS operation,
            t.reason AS reason,

            t.referenceId AS referenceId,

            CASE
                 WHEN t.reason = com.letraaletra.api.features.transaction.domain.TransactionReason.SHOP_PURCHASE THEN 'OFFER'
                 WHEN t.reason = com.letraaletra.api.features.transaction.domain.TransactionReason.LEVEL_UP THEN 'LEVEL'
                 WHEN t.reason IN (
                     com.letraaletra.api.features.transaction.domain.TransactionReason.ADMIN_GIVE,
                     com.letraaletra.api.features.transaction.domain.TransactionReason.ADMIN_REVOKE
                 ) THEN 'ADMIN'
                 ELSE NULL
             END AS referenceType,

             CASE
                 WHEN t.reason = com.letraaletra.api.features.transaction.domain.TransactionReason.SHOP_PURCHASE THEN o.title
                 WHEN t.reason = com.letraaletra.api.features.transaction.domain.TransactionReason.LEVEL_UP THEN CONCAT('Nível ', l.level)
                 WHEN t.reason IN (
                     com.letraaletra.api.features.transaction.domain.TransactionReason.ADMIN_GIVE,
                     com.letraaletra.api.features.transaction.domain.TransactionReason.ADMIN_REVOKE
                 ) THEN a.name
                 ELSE NULL
             END AS referenceName,

            t.createdAt AS transactionDate

        FROM TransactionJpaEntity t

        JOIN com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserJpaEntity u
            ON u.id = t.userId

        LEFT JOIN com.letraaletra.api.features.offers.infrastructure.persistence.postgres.entity.OfferJpaEntity o
            ON o.id = t.referenceId
           AND t.reason = com.letraaletra.api.features.transaction.domain.TransactionReason.SHOP_PURCHASE

        LEFT JOIN com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelJpaEntity l
            ON l.id = t.referenceId
           AND t.reason = com.letraaletra.api.features.transaction.domain.TransactionReason.LEVEL_UP

        LEFT JOIN com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminJpaEntity a
            ON a.id = t.referenceId
           AND t.reason IN (
                com.letraaletra.api.features.transaction.domain.TransactionReason.ADMIN_GIVE,
                com.letraaletra.api.features.transaction.domain.TransactionReason.ADMIN_REVOKE
           )
        """;

    private final EntityManager entityManager;

    @Inject
    public JpaTransactionRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<TransactionDetails> find(UUID id) {
        try {
            Tuple tuple = entityManager.createQuery(
                            FIND_DETAILS + " WHERE t.transactionId = :id", Tuple.class)
                    .setParameter("id", id)
                    .getSingleResult();
            return Optional.of(TransactionMapper.toDetails(toProjection(tuple)));
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    public PageResult<TransactionDetails> get(TransactionsPage page) {
        return pageDetails("", q -> { }, page);
    }

    @Override
    public PageResult<TransactionDetails> getByUserId(UUID userId, TransactionsPage page) {
        return pageDetails(" WHERE t.userId = :userId",
                q -> q.setParameter("userId", userId), page);
    }

    @Override
    @Transactional
    public Transaction save(Transaction transaction) {
        TransactionJpaEntity entity = TransactionMapper.toEntity(transaction);
        TransactionJpaEntity managed = entityManager.find(TransactionJpaEntity.class,
                entity.getTransactionId());
        TransactionJpaEntity saved;
        if (managed == null) {
            entityManager.persist(entity);
            entityManager.flush();
            saved = entity;
        } else {
            saved = entityManager.merge(entity);
        }
        return TransactionMapper.toDomain(saved);
    }

    @Override
    public boolean existsOfferPurchase(UUID userId, UUID referenceId) {
        Boolean exists = entityManager.createQuery("""
                        SELECT COUNT(t) > 0
                        FROM TransactionJpaEntity t
                        WHERE t.userId = :userId
                          AND t.referenceId = :referenceId
                          AND t.reason = :reason
                        """, Boolean.class)
                .setParameter("userId", userId)
                .setParameter("referenceId", referenceId)
                .setParameter("reason", TransactionReason.SHOP_PURCHASE)
                .getSingleResult();
        return Boolean.TRUE.equals(exists);
    }

    private PageResult<TransactionDetails> pageDetails(
            String where, java.util.function.Consumer<jakarta.persistence.TypedQuery<Tuple>> binder,
            TransactionsPage page) {
        var query = entityManager.createQuery(FIND_DETAILS + where + orderBy(page.sort()), Tuple.class);
        binder.accept(query);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<TransactionDetails> content = query.getResultList().stream()
                .map(this::toProjection)
                .map(TransactionMapper::toDetails)
                .toList();

        String countJpql = "SELECT COUNT(t) " + FIND_DETAILS.substring(FIND_DETAILS.indexOf("FROM")) + where;
        var countQuery = entityManager.createQuery(countJpql, Long.class);
        // Rebind apenas parametros nao-Tuple nao e generico: o binder de Tuple
        // tambem aceita TypedQuery<Long> via erasure quando so usa setParameter.
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.function.Consumer<jakarta.persistence.TypedQuery<Long>> countBinder =
                (java.util.function.Consumer) binder;
        countBinder.accept(countQuery);
        Long total = countQuery.getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total,
                page.page(), page.size(), page.sort());
    }

    private TransactionProjection toProjection(Tuple t) {
        return new TransactionProjectionRecord(
                t.get("transactionId", UUID.class),
                t.get("userId", UUID.class),
                t.get("username", String.class),
                t.get("coinType", CoinType.class),
                orZeroLong(t.get("amount", Long.class)),
                orZeroLong(t.get("balanceBefore", Long.class)),
                orZeroLong(t.get("balanceAfter", Long.class)),
                t.get("operation", OperationType.class),
                t.get("reason", TransactionReason.class),
                t.get("referenceId", UUID.class),
                t.get("referenceType", String.class),
                t.get("referenceName", String.class),
                t.get("transactionDate", LocalDateTime.class));
    }

    private static long orZeroLong(Long v) {
        return v == null ? 0L : v;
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
            String field = order.getProperty().equals("transactionDate")
                    || order.getProperty().equals("createdAt")
                    ? "t.createdAt" : "t." + order.getProperty();
            parts.add(field + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }

    private record TransactionProjectionRecord(
            UUID transactionId,
            UUID userId,
            String username,
            CoinType coinType,
            long amount,
            long balanceBefore,
            long balanceAfter,
            OperationType operation,
            TransactionReason reason,
            UUID referenceId,
            String referenceType,
            String referenceName,
            LocalDateTime transactionDate
    ) implements TransactionProjection {
        @Override public UUID getTransactionId() { return transactionId; }
        @Override public UUID getUserId() { return userId; }
        @Override public String getUsername() { return username; }
        @Override public CoinType getCoinType() { return coinType; }
        @Override public long getAmount() { return amount; }
        @Override public long getBalanceBefore() { return balanceBefore; }
        @Override public long getBalanceAfter() { return balanceAfter; }
        @Override public OperationType getOperation() { return operation; }
        @Override public TransactionReason getReason() { return reason; }
        @Override public UUID getReferenceId() { return referenceId; }
        @Override public String getReferenceType() { return referenceType; }
        @Override public String getReferenceName() { return referenceName; }
        @Override public LocalDateTime getTransactionDate() { return transactionDate; }
    }
}
