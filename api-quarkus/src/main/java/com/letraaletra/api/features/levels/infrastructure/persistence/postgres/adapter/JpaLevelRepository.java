package com.letraaletra.api.features.levels.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelReward;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelJpaEntity;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelRewardJpaEntity;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.mapper.LevelMapper;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.mapper.LevelProcedureMapper;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.mapper.LevelRewardMapper;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaLevelRepository} (Spring).
 * Procedures {@code sp_level_*} via JDBC com fallback EntityManager.
 */
@ApplicationScoped
public class JpaLevelRepository implements LevelRepository {

    private final EntityManager entityManager;
    private final DataSource dataSource;

    @Inject
    public JpaLevelRepository(EntityManager entityManager, DataSource dataSource) {
        this.entityManager = entityManager;
        this.dataSource = dataSource;
    }

    @Override
    public PageResult<Level> get(LevelsPage page) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sp_level_find_page(?, ?, ?, ?)")) {
            ps.setInt(1, page.size());
            ps.setInt(2, page.page() * page.size());
            ps.setString(3, sortField());
            ps.setString(4, sortDir(page.sort()));
            List<Level> content = new ArrayList<>();
            long total = 0L;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    content.add(LevelProcedureMapper.toDomain(rs));
                    total = rs.getLong("total_count");
                }
            }
            if (content.isEmpty()) {
                return new PageResult<>(List.of(), 0, page.page(), page.size(), page.sort());
            }
            return new PageResult<>(applySort(content, page.sort()), total,
                    page.page(), page.size(), page.sort());
        } catch (SQLException ex) {
            if (!isProcedureMissing(ex)) {
                throw ProcedureExceptionTranslator.translateGeneric(ex);
            }
            return legacyGet(page);
        }
    }

    @Override
    public boolean existsByLevel(int level) {
        Long c = entityManager.createQuery(
                        "SELECT COUNT(l) FROM LevelJpaEntity l WHERE l.level = :level", Long.class)
                .setParameter("level", level)
                .getSingleResult();
        return c != null && c > 0;
    }

    @Override
    @Transactional
    public void delete(Level level) {
        LevelJpaEntity managed = entityManager.find(LevelJpaEntity.class, level.getLevelId());
        if (managed != null) {
            entityManager.remove(managed);
        }
    }

    @Override
    public Optional<Level> find(UUID id) {
        try {
            List<Level> rows = queryLevels("SELECT * FROM sp_level_find_by_id(?)", id);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                return legacyFindById(id);
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public Optional<Level> findByLevel(int level) {
        try {
            List<Level> rows = queryLevels("SELECT * FROM sp_level_find_by_value(?)", level);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                return legacyFindByLevel(level);
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public int findBiggestLevel() {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT sp_level_find_biggest()")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int v = rs.getInt(1);
                    return rs.wasNull() ? 0 : v;
                }
                return 0;
            }
        } catch (SQLException ex) {
            if (!isProcedureMissing(ex)) {
                throw ProcedureExceptionTranslator.translateGeneric(ex);
            }
            Integer v = entityManager.createQuery(
                            "SELECT MAX(l.level) FROM LevelJpaEntity l", Integer.class)
                    .getSingleResult();
            return v == null ? 0 : v;
        }
    }

    @Override
    @Transactional
    public void save(Level level) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareCall("CALL sp_level_save(?, ?, ?::jsonb)")) {
            ps.setObject(1, level.getLevelId());
            ps.setInt(2, level.getLevel());
            ps.setString(3, LevelProcedureMapper.rewardsToJson(level));
            ps.execute();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                legacySave(level);
                return;
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    // ---------- legacy / fallback ----------

    private List<Level> queryLevels(String sql, Object param) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                List<Level> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(LevelProcedureMapper.toDomain(rs));
                }
                return out;
            }
        }
    }

    private PageResult<Level> legacyGet(LevelsPage page) {
        String base = "SELECT l FROM LevelJpaEntity l";
        var query = entityManager.createQuery(base + orderBy(page.sort()), LevelJpaEntity.class);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<LevelJpaEntity> entities = query.getResultList();
        java.util.Map<UUID, List<LevelReward>> rewardsByLevel = loadRewardsGrouped(
                entities.stream().map(LevelJpaEntity::getId).toList());
        List<Level> content = entities.stream()
                .map(e -> LevelMapper.toDomain(e, rewardsByLevel.getOrDefault(e.getId(), List.of())))
                .toList();
        Long total = entityManager.createQuery("SELECT COUNT(l) FROM LevelJpaEntity l", Long.class)
                .getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total, page.page(), page.size(), page.sort());
    }

    private Optional<Level> legacyFindById(UUID id) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT l FROM LevelJpaEntity l WHERE l.id = :id", LevelJpaEntity.class)
                .setParameter("id", id)
                .getResultStream().findFirst()
                .map(e -> LevelMapper.toDomain(e, loadRewards(e.getId())));
    }

    private Optional<Level> legacyFindByLevel(int level) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT l FROM LevelJpaEntity l WHERE l.level = :level", LevelJpaEntity.class)
                .setParameter("level", level)
                .getResultStream().findFirst()
                .map(e -> LevelMapper.toDomain(e, loadRewards(e.getId())));
    }

    private void legacySave(Level level) {
        LevelJpaEntity entity = LevelMapper.toEntity(level);
        LevelJpaEntity managed = entityManager.find(LevelJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
        entityManager.flush();
        entityManager.createQuery("DELETE FROM LevelRewardJpaEntity r WHERE r.levelId = :levelId")
                .setParameter("levelId", level.getLevelId())
                .executeUpdate();
        entityManager.clear();
        for (LevelReward levelReward : level.getRewards()) {
            entityManager.persist(LevelRewardMapper.toEntity(level.getLevelId(), levelReward));
        }
    }

    private List<LevelReward> loadRewards(UUID levelId) {
        return loadRewardsGrouped(List.of(levelId)).getOrDefault(levelId, List.of());
    }

    private java.util.Map<UUID, List<LevelReward>> loadRewardsGrouped(java.util.Collection<UUID> levelIds) {
        if (levelIds == null || levelIds.isEmpty()) {
            return java.util.Map.of();
        }
        TypedQuery<LevelRewardJpaEntity> rewardsQuery = entityManager.createQuery(
                "SELECT r FROM LevelRewardJpaEntity r WHERE r.levelId IN :levelIds",
                LevelRewardJpaEntity.class);
        rewardsQuery.setParameter("levelIds", new ArrayList<>(levelIds));
        return rewardsQuery.getResultList().stream()
                .filter(entity -> entity.getRewardType() != RewardType.ITEM
                        || entity.getRewardReference() != null)
                .collect(java.util.stream.Collectors.groupingBy(
                        LevelRewardJpaEntity::getLevelId,
                        java.util.stream.Collectors.mapping(JpaLevelRepository::toReward, java.util.stream.Collectors.toList())));
    }

    private static LevelReward toReward(LevelRewardJpaEntity entity) {
        Reward reward = switch (entity.getRewardType()) {
            case COIN -> new SoftCoinsReward(entity.getQuantity());
            case GEMS -> new HardGemsReward(entity.getQuantity());
            case ITEM -> new ItemGrantReward(entity.getRewardReference(), entity.getQuantity());
        };
        return LevelRewardMapper.toDomain(entity, reward);
    }

    private String orderBy(SortSpec sort) {
        SortSpec effective = sort == null || sort.isUnsorted() ? SortSpec.by("level") : sort.and(SortSpec.by("level"));
        List<String> parts = new ArrayList<>();
        for (SortSpec.Order order : effective.getOrders()) {
            if (!"level".equals(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
            }
            parts.add("l.level" + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }

    private List<Level> applySort(List<Level> content, SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return content;
        }
        Comparator<Level> combined = null;
        for (SortSpec.Order order : sort.getOrders()) {
            if (!"level".equalsIgnoreCase(order.getProperty())) {
                continue;
            }
            Comparator<Level> next = Comparator.comparingInt(Level::getLevel);
            if (order.isDescending()) {
                next = next.reversed();
            }
            combined = combined == null ? next : combined.thenComparing(next);
        }
        return combined == null ? content : content.stream().sorted(combined).toList();
    }

    private static String sortField() {
        return "level";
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
