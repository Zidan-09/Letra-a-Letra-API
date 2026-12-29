package com.letraaletra.api.features.offers.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OfferReward;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.entity.OfferJpaEntity;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.entity.OfferRewardJpaEntity;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.mapper.OfferMapper;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.mapper.OfferProcedureMapper;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.mapper.OfferRewardMapper;
import com.letraaletra.api.features.reward.domain.HardGemsReward;
import com.letraaletra.api.features.reward.domain.ItemGrantReward;
import com.letraaletra.api.features.reward.domain.Reward;
import com.letraaletra.api.features.reward.domain.RewardType;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;
import com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaOfferRepository} (Spring).
 * Procedures {@code sp_offer_*} via JDBC com fallback EntityManager.
 * {@code expireOffers()} em JPQL bulk com flush/clear (espelha {@code @Modifying}).
 */
@ApplicationScoped
public class JpaOfferRepository implements OfferRepository {

    private final EntityManager entityManager;
    private final DataSource dataSource;

    @Inject
    public JpaOfferRepository(EntityManager entityManager, DataSource dataSource) {
        this.entityManager = entityManager;
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Offer> findById(UUID offerId) {
        try {
            List<Offer> rows = queryOffers("SELECT * FROM sp_offer_find_by_id(?)", offerId);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFindById(offerId);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public PageResult<Offer> get(OffersPage page) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sp_offer_find_page(?, ?, ?, ?)")) {
            ps.setInt(1, page.size());
            ps.setInt(2, page.page() * page.size());
            ps.setString(3, sortField(page.sort()));
            ps.setString(4, sortDir(page.sort()));
            List<Offer> content = new ArrayList<>();
            long total = 0L;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    content.add(OfferProcedureMapper.toDomain(rs));
                    total = rs.getLong("total_count");
                }
            }
            if (content.isEmpty()) {
                return new PageResult<>(List.of(), 0, page.page(), page.size(), page.sort());
            }
            return new PageResult<>(content, total, page.page(), page.size(), page.sort());
        } catch (SQLException ex) {
            if (!isProcedureMissing(ex)) {
                throw ProcedureExceptionTranslator.translateGeneric(ex);
            }
            return legacyGet(page);
        }
    }

    @Override
    public List<Offer> getActiveOffers() {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sp_offer_find_active()")) {
            List<Offer> out = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(OfferProcedureMapper.toDomain(rs));
                }
            }
            return out;
        } catch (SQLException ex) {
            if (!isProcedureMissing(ex)) {
                throw ProcedureExceptionTranslator.translateGeneric(ex);
            }
            return legacyGetActive();
        }
    }

    @Override
    @Transactional
    public void save(Offer offer) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareCall(
                     "CALL sp_offer_save(?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)")) {
            ps.setObject(1, offer.getOfferId());
            ps.setString(2, offer.getTitle());
            ps.setString(3, offer.getCoinType().name());
            ps.setBigDecimal(4, offer.getPrice());
            ps.setBoolean(5, offer.isActive());
            ps.setBoolean(6, offer.isRepeatable());
            ps.setBoolean(7, offer.isHasExpiration());
            ps.setTimestamp(8, offer.getExpiresAt() != null ? Timestamp.valueOf(offer.getExpiresAt()) : null);
            ps.setTimestamp(9, offer.getCreatedAt() != null ? Timestamp.valueOf(offer.getCreatedAt()) : null);
            ps.setString(10, OfferProcedureMapper.rewardsToJson(offer));
            ps.execute();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                legacySave(offer);
                return;
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    @Transactional
    public void delete(Offer offer) {
        OfferJpaEntity managed = entityManager.find(OfferJpaEntity.class, offer.getOfferId());
        if (managed != null) {
            entityManager.remove(managed);
        }
    }

    @Override
    @Transactional
    public void expireOffers() {
        entityManager.flush();
        entityManager.createQuery("""
                        UPDATE OfferJpaEntity o
                        SET o.active = false
                        WHERE o.active = true
                          AND o.hasExpiration = true
                          AND o.expiresAt <= :now
                        """)
                .setParameter("now", LocalDateTime.now())
                .executeUpdate();
        entityManager.clear();
    }

    @Override
    public List<UUID> findActiveExpiredIds() {
        return entityManager.createQuery("""
                        SELECT o.id
                        FROM OfferJpaEntity o
                        WHERE o.active = true
                          AND o.hasExpiration = true
                          AND o.expiresAt <= :now
                        """, UUID.class)
                .setParameter("now", LocalDateTime.now())
                .getResultList();
    }

    // ---------- legacy / fallback ----------

    private List<Offer> queryOffers(String sql, Object param) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                List<Offer> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(OfferProcedureMapper.toDomain(rs));
                }
                return out;
            }
        }
    }

    private Optional<Offer> legacyFindById(UUID offerId) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT o FROM OfferJpaEntity o WHERE o.id = :id", OfferJpaEntity.class)
                .setParameter("id", offerId)
                .getResultStream().findFirst()
                .map(entity -> OfferMapper.toDomain(entity, loadRewards(entity.getId())));
    }

    private PageResult<Offer> legacyGet(OffersPage page) {
        TypedQuery<OfferJpaEntity> query = entityManager.createQuery(
                "SELECT o FROM OfferJpaEntity o" + orderBy(page.sort()), OfferJpaEntity.class);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<OfferJpaEntity> entities = query.getResultList();
        Map<UUID, List<OfferReward>> rewardsByOffer = loadRewardsGrouped(
                entities.stream().map(OfferJpaEntity::getId).toList());
        List<Offer> content = entities.stream()
                .map(entity -> OfferMapper.toDomain(entity,
                        rewardsByOffer.getOrDefault(entity.getId(), List.of())))
                .toList();
        Long total = entityManager.createQuery("SELECT COUNT(o) FROM OfferJpaEntity o", Long.class)
                .getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total, page.page(), page.size(), page.sort());
    }

    private List<Offer> legacyGetActive() {
        List<OfferJpaEntity> entities = entityManager.createQuery(
                        "SELECT o FROM OfferJpaEntity o WHERE o.active = :active", OfferJpaEntity.class)
                .setParameter("active", true)
                .getResultList();
        Map<UUID, List<OfferReward>> rewardsByOffer = loadRewardsGrouped(
                entities.stream().map(OfferJpaEntity::getId).toList());
        return entities.stream()
                .map(entity -> OfferMapper.toDomain(entity,
                        rewardsByOffer.getOrDefault(entity.getId(), List.of())))
                .toList();
    }

    private void legacySave(Offer offer) {
        OfferJpaEntity entity = OfferMapper.toEntity(offer);
        OfferJpaEntity managed = entityManager.find(OfferJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
        entityManager.flush();
        entityManager.createQuery("DELETE FROM OfferRewardJpaEntity r WHERE r.offerId = :offerId")
                .setParameter("offerId", entity.getId())
                .executeUpdate();
        entityManager.clear();
        for (OfferReward reward : offer.getRewards()) {
            entityManager.persist(OfferRewardMapper.toEntity(entity.getId(), reward));
        }
    }

    private List<OfferReward> loadRewards(UUID offerId) {
        return loadRewardsGrouped(List.of(offerId)).getOrDefault(offerId, List.of());
    }

    private Map<UUID, List<OfferReward>> loadRewardsGrouped(List<UUID> offerIds) {
        if (offerIds.isEmpty()) {
            return Map.of();
        }
        List<OfferRewardJpaEntity> entities = entityManager.createQuery(
                        "SELECT r FROM OfferRewardJpaEntity r WHERE r.offerId IN :ids",
                        OfferRewardJpaEntity.class)
                .setParameter("ids", offerIds)
                .getResultList();

        return entities.stream()
                .filter(entity -> entity.getRewardType() != RewardType.ITEM
                        || entity.getRewardReference() != null)
                .collect(Collectors.groupingBy(
                        OfferRewardJpaEntity::getOfferId,
                        Collectors.mapping(JpaOfferRepository::toReward, Collectors.toList())
                ));
    }

    private static OfferReward toReward(OfferRewardJpaEntity entity) {
        Reward reward = switch (entity.getRewardType()) {
            case COIN -> new SoftCoinsReward(entity.getQuantity());
            case GEMS -> new HardGemsReward(entity.getQuantity());
            case ITEM -> new ItemGrantReward(entity.getRewardReference(), entity.getQuantity());
        };
        return OfferRewardMapper.toDomain(entity, reward);
    }

    private String orderBy(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (SortSpec.Order order : sort.getOrders()) {
            String field = switch (order.getProperty()) {
                case "title", "price", "active" -> "o." + order.getProperty();
                case "createdAt" -> "o.createdAt";
                case "expiresAt" -> "o.expiresAt";
                default -> throw new IllegalArgumentException(
                        "Unsupported sort property: " + order.getProperty());
            };
            parts.add(field + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }

    private static String sortField(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "created_at";
        }
        return switch (sort.getOrders().get(0).getProperty()) {
            case "title" -> "title";
            case "price" -> "price";
            case "createdAt" -> "created_at";
            case "expiresAt" -> "expires_at";
            case "active" -> "active";
            default -> "created_at";
        };
    }

    private static String sortDir(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ASC";
        }
        return sort.getOrders().get(0).isDescending() ? "DESC" : "ASC";
    }

    private boolean isProcedureMissing(Throwable ex) {
        for (Throwable cur = ex; cur != null; cur = cur.getCause()) {
            if (cur instanceof SQLException sql) {
                String state = sql.getSQLState();
                if ("42883".equals(state) || "42P01".equals(state) || "42501".equals(state)) {
                    return true;
                }
            }
            // Erros de dominio (Pxxxx) e de constraint NAO sao "procedure ausente":
            // cair no fallback EM apos um erro da procedure dentro do @Transactional
            // envenenaria a tx ("current transaction is aborted").
            if (cur instanceof SQLException sql2) {
                String st = sql2.getSQLState();
                if (st != null && (st.startsWith("P0") || st.equals("23505") || st.equals("23514")
                        || st.equals("23503") || st.equals("22001"))) {
                    return false;
                }
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase();
                if (lower.contains("sp_") || lower.contains("h2") || lower.contains("syntax error")
                        || lower.contains("function") || lower.contains("procedure")
                        || lower.contains("does not exist")) {
                    return true;
                }
            }
            if (cur.getCause() == cur) {
                break;
            }
        }
        return false;
    }
}
