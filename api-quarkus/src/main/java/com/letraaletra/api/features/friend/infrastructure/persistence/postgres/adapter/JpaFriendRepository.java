package com.letraaletra.api.features.friend.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendStatus;
import com.letraaletra.api.features.friend.domain.FriendsPage;
import com.letraaletra.api.features.friend.domain.repository.FriendRepository;
import com.letraaletra.api.features.friend.infrastructure.persistence.postgres.entity.FriendId;
import com.letraaletra.api.features.friend.infrastructure.persistence.postgres.entity.FriendJpaEntity;
import com.letraaletra.api.features.friend.infrastructure.persistence.postgres.mapper.FriendMapper;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Port Quarkus (opcao B) de {@code JpaFriendRepository} (Spring). JPQLs preservadas. */
@ApplicationScoped
public class JpaFriendRepository implements FriendRepository {

    private static final Logger logger = LoggerFactory.getLogger(JpaFriendRepository.class);
    private static final Set<String> ALLOWED_SORTS = Set.of("requestDate", "status");

    private final EntityManager entityManager;

    @Inject
    public JpaFriendRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public PageResult<Friend> getFriends(UUID userId, FriendsPage page) {
        String base = "SELECT r FROM FriendJpaEntity r WHERE (r.friendId.userId1 = :userId "
                + "OR r.friendId.userId2 = :userId) AND r.status = :status";
        var query = entityManager.createQuery(base + orderBy(page.sort()), FriendJpaEntity.class);
        query.setParameter("userId", userId);
        query.setParameter("status", FriendStatus.ACCEPT);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<Friend> content = query.getResultList().stream().map(FriendMapper::toDomain).toList();

        Long total = entityManager.createQuery(
                        "SELECT COUNT(r) FROM FriendJpaEntity r WHERE (r.friendId.userId1 = :userId "
                                + "OR r.friendId.userId2 = :userId) AND r.status = :status", Long.class)
                .setParameter("userId", userId)
                .setParameter("status", FriendStatus.ACCEPT)
                .getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total, page.page(), page.size(), page.sort());
    }

    @Override
    public List<Friend> getPendingRequests(UUID userId) {
        return entityManager.createQuery(
                        "SELECT r FROM FriendJpaEntity r WHERE r.friendId.userId2 = :receiverId AND r.status = :status",
                        FriendJpaEntity.class)
                .setParameter("receiverId", userId)
                .setParameter("status", FriendStatus.PENDING)
                .getResultList()
                .stream().map(FriendMapper::toDomain).toList();
    }

    @Override
    public List<Friend> getSentPendingRequests(UUID userId) {
        return entityManager.createQuery(
                        "SELECT r FROM FriendJpaEntity r WHERE r.friendId.userId1 = :senderId AND r.status = :status",
                        FriendJpaEntity.class)
                .setParameter("senderId", userId)
                .setParameter("status", FriendStatus.PENDING)
                .getResultList()
                .stream().map(FriendMapper::toDomain).toList();
    }

    @Override
    public Optional<Friend> find(UUID userId1, UUID userId2) {
        List<FriendJpaEntity> matches = entityManager.createQuery("""
                        SELECT r FROM FriendJpaEntity r
                        WHERE (r.friendId.userId1 = :userId1 AND r.friendId.userId2 = :userId2)
                           OR (r.friendId.userId1 = :userId2 AND r.friendId.userId2 = :userId1)
                        ORDER BY CASE WHEN r.status = :pending THEN 0 ELSE 1 END, r.requestDate DESC
                        """, FriendJpaEntity.class)
                .setParameter("userId1", userId1)
                .setParameter("userId2", userId2)
                .setParameter("pending", FriendStatus.PENDING)
                .getResultList();

        if (matches.isEmpty()) {
            return Optional.empty();
        }
        if (matches.size() > 1) {
            logger.warn("Duplicate friendship rows detected for pair ({}, {}): {} rows. Resolving deterministically.",
                    userId1, userId2, matches.size());
        }
        return Optional.of(FriendMapper.toDomain(matches.getFirst()));
    }

    @Override
    @Transactional
    public void save(Friend friend) {
        FriendJpaEntity entity = FriendMapper.toEntity(friend);
        FriendId id = entity.getFriendId();
        FriendJpaEntity managed = entityManager.find(FriendJpaEntity.class, id);
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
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
            parts.add("r." + order.getProperty() + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }
}
