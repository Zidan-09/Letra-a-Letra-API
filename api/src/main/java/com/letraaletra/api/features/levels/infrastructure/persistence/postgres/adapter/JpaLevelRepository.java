package com.letraaletra.api.features.levels.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelReward;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelJpaEntity;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelRewardJpaEntity;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.jpa.SpringDataLevelRepository;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.jpa.SpringDataLevelRewardRepository;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.mapper.LevelMapper;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.mapper.LevelProcedureMapper;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.mapper.LevelRewardMapper;
import com.letraaletra.api.features.reward.domain.ItemGrantReward;
import com.letraaletra.api.features.reward.domain.HardGemsReward;
import com.letraaletra.api.features.reward.domain.Reward;
import com.letraaletra.api.features.reward.domain.RewardType;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;
import com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.shared.infrastructure.presentation.SpringPaginationMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaLevelRepository implements LevelRepository {
    private final SpringDataLevelRepository repository;
    private final SpringDataLevelRewardRepository levelRewardRepository;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public JpaLevelRepository(
            SpringDataLevelRepository repository,
            SpringDataLevelRewardRepository levelRewardRepository,
            @Autowired(required = false) JdbcTemplate jdbcTemplate
    ) {
        this.repository = repository;
        this.levelRewardRepository = levelRewardRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public JpaLevelRepository(
            SpringDataLevelRepository repository,
            SpringDataLevelRewardRepository levelRewardRepository
    ) {
        this(repository, levelRewardRepository, null);
    }

    @Override
    public PageResult<Level> get(LevelsPage page) {
        if (jdbcTemplate == null) {
            Pageable pageable = SpringPaginationMapper.toPageable(page.page(), page.size(), page.sort().and(SortSpec.by("level")));
            Page<com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelJpaEntity> entities = repository.findAll(pageable);
            java.util.Map<UUID, List<LevelReward>> rewardsByLevel = loadRewardsGrouped(
                    entities.stream().map(e -> e.getId()).toList());
            return SpringPaginationMapper.toPageResult(entities.map(entity ->
                    LevelMapper.toDomain(entity, rewardsByLevel.getOrDefault(entity.getId(), List.of()))));
        }
        try {
            int limit = page.size();
            int offset = page.page() * page.size();
            List<LevelPageRow> rows = jdbcTemplate.query(
                    "SELECT * FROM sp_level_find_page(?, ?, ?, ?)",
                    (rs, rowNum) -> {
                        Level l = LevelProcedureMapper.toDomain(rs);
                        long total = rs.getLong("total_count");
                        return new LevelPageRow(l, total);
                    },
                    limit, offset, sortField(page.sort()), sortDir(page.sort())
            );
            if (rows.isEmpty()) {
                return new PageResult<>(List.of(), 0, page.page(), page.size(), page.sort());
            }
            long total = rows.get(0).total();
            List<Level> content = applySort(rows.stream().map(LevelPageRow::level).toList(), page.sort());
            return new PageResult<>(content, total, page.page(), page.size(), page.sort());
        } catch (DataAccessException ex) {
            if (isProcedureMissing(ex)) {
                Pageable pageable = SpringPaginationMapper.toPageable(page.page(), page.size(), page.sort().and(SortSpec.by("level")));
                Page<com.letraaletra.api.features.levels.infrastructure.persistence.postgres.entity.LevelJpaEntity> entities = repository.findAll(pageable);
                java.util.Map<UUID, List<LevelReward>> rewardsByLevel = loadRewardsGrouped(
                        entities.stream().map(e -> e.getId()).toList());
                return SpringPaginationMapper.toPageResult(entities.map(entity ->
                        LevelMapper.toDomain(entity, rewardsByLevel.getOrDefault(entity.getId(), List.of()))));
            }
            throw ProcedureExceptionTranslator.translate(ex);
        }
    }

    private List<Level> applySort(List<Level> content, SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return content;
        }

        java.util.Comparator<Level> combined = null;
        for (SortSpec.Order order : sort.getOrders()) {
            java.util.Comparator<Level> next = comparatorFor(order.getProperty());
            if (next == null) {
                continue;
            }
            if (order.isDescending()) {
                next = next.reversed();
            }
            combined = combined == null ? next : combined.thenComparing(next);
        }

        if (combined == null) {
            return content;
        }

        return content.stream().sorted(combined).toList();
    }

    private java.util.Comparator<Level> comparatorFor(String property) {
        if ("level".equalsIgnoreCase(property)) {
            return java.util.Comparator.comparingInt(Level::getLevel);
        }
        return null;
    }

    private boolean isProcedureMissing(DataAccessException ex) {
        if (ex instanceof org.springframework.jdbc.BadSqlGrammarException) return true;
        String msg = ex.getMessage();
        if (msg != null) {
            String lower = msg.toLowerCase();
            if (lower.contains("sp_") || lower.contains("h2") || lower.contains("syntax error") || lower.contains("function") || lower.contains("procedure")) return true;
        }
        Throwable cause = ex.getCause();
        while (cause != null) {
            String cmsg = cause.getMessage();
            if (cmsg != null) {
                String lower = cmsg.toLowerCase();
                if (lower.contains("sp_") || lower.contains("h2") || lower.contains("syntax error")) return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    @Override
    public boolean existsByLevel(int level) {
        return repository.existsByLevel(level);
    }

    @Override
    public void delete(Level level) {
        LevelJpaEntity entity = LevelMapper.toEntity(level);
        repository.delete(entity);
    }

    @Override
    public Optional<Level> find(UUID id) {
        if (jdbcTemplate == null) {
            return repository.findById(id).map(entity -> LevelMapper.toDomain(entity, loadRewards(id)));
        }
        try {
            List<Level> result = jdbcTemplate.query(
                    "SELECT * FROM sp_level_find_by_id(?)",
                    (rs, rowNum) -> LevelProcedureMapper.toDomain(rs),
                    id
            );
            return result.stream().findFirst();
        } catch (DataAccessException ex) {
            if (isProcedureMissing(ex)) return repository.findById(id).map(entity -> LevelMapper.toDomain(entity, loadRewards(id)));
            throw ProcedureExceptionTranslator.translate(ex);
        }
    }

    @Override
    public Optional<Level> findByLevel(int level) {
        if (jdbcTemplate == null) {
            return repository.findByLevel(level).map(entity -> LevelMapper.toDomain(entity, loadRewards(entity.getId())));
        }
        try {
            List<Level> result = jdbcTemplate.query(
                    "SELECT * FROM sp_level_find_by_value(?)",
                    (rs, rowNum) -> LevelProcedureMapper.toDomain(rs),
                    level
            );
            return result.stream().findFirst();
        } catch (DataAccessException ex) {
            if (isProcedureMissing(ex)) return repository.findByLevel(level).map(entity -> LevelMapper.toDomain(entity, loadRewards(entity.getId())));
            throw ProcedureExceptionTranslator.translate(ex);
        }
    }

    @Override
    public int findBiggestLevel() {
        if (jdbcTemplate == null) {
            return Optional.ofNullable(repository.findBiggestLevel()).orElse(0);
        }
        try {
            Integer v = jdbcTemplate.queryForObject("SELECT sp_level_find_biggest()", Integer.class);
            return v != null ? v : 0;
        } catch (DataAccessException ex) {
            if (isProcedureMissing(ex)) return Optional.ofNullable(repository.findBiggestLevel()).orElse(0);
            throw ProcedureExceptionTranslator.translate(ex);
        }
    }

    @Override
    @Transactional
    public void save(Level level) {
        if (jdbcTemplate == null) {
            legacySave(level);
            return;
        }
        try {
            String rewardsJson = LevelProcedureMapper.rewardsToJson(level);
            jdbcTemplate.update(
                    "CALL sp_level_save(?, ?, ?::jsonb)",
                    level.getLevelId(),
                    level.getLevel(),
                    rewardsJson
            );
        } catch (DataAccessException ex) {
            if (isProcedureMissing(ex)) {
                legacySave(level);
                return;
            }
            throw ProcedureExceptionTranslator.translate(ex);
        }
    }

    private void legacySave(Level level) {
        repository.save(LevelMapper.toEntity(level));
        levelRewardRepository.deleteByLevelId(level.getLevelId());
        List<LevelRewardJpaEntity> rewards = level.getRewards().stream().map(reward -> LevelRewardMapper.toEntity(level.getLevelId(), reward)).toList();
        levelRewardRepository.saveAll(rewards);
    }

    private List<LevelReward> loadRewards(UUID levelId) {
        return loadRewardsGrouped(List.of(levelId)).getOrDefault(levelId, List.of());
    }

    private java.util.Map<UUID, List<LevelReward>> loadRewardsGrouped(java.util.Collection<UUID> levelIds) {
        if (levelIds == null || levelIds.isEmpty()) {
            return java.util.Map.of();
        }
        return levelRewardRepository.findByLevelIdIn(levelIds).stream()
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

    private static String sortField(SortSpec sort) {
        return "level";
    }

    private static String sortDir(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ASC";
        }
        return sort.getOrders().get(0).isDescending() ? "DESC" : "ASC";
    }

    private record LevelPageRow(Level level, long total) {}
}

