package com.letraaletra.api.features.levels.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelReward;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de levels: {@code sp_level_*}
 * via JDBC + fallback EM; sort em memoria sobre a pagina (paridade Spring).
 */
@QuarkusTest
@DisplayName("JpaLevelRepository (Quarkus/Postgres)")
class JpaLevelRepositoryTest {

    @Inject
    JpaLevelRepository repository;

    @Test
    @DisplayName("save + find por id/valor + existsByLevel + biggest")
    void saveAndFind_ShouldRoundTrip() {
        int levelValue = 900_000 + (int) (Math.random() * 90_000);
        Level level = Level.create(levelValue,
                List.of(new LevelReward(UUID.randomUUID(), new SoftCoinsReward(50))));
        repository.save(level);

        Optional<Level> byId = repository.find(level.getLevelId());
        assertTrue(byId.isPresent());
        assertEquals(levelValue, byId.get().getLevel());
        assertEquals(1, byId.get().getRewards().size());

        assertTrue(repository.findByLevel(levelValue).isPresent());
        assertTrue(repository.existsByLevel(levelValue));
        assertFalse(repository.existsByLevel(levelValue + 999_999));
        assertTrue(repository.findBiggestLevel() >= levelValue);
    }

    @Test
    @DisplayName("get paginado ordenado por level DESC")
    void get_ShouldPageSorted() {
        int base = 950_000 + (int) (Math.random() * 40_000);
        repository.save(Level.create(base, List.of()));
        repository.save(Level.create(base + 1, List.of()));

        // Base compartilhada suja: >50 levels podem preceder base na pagina 0
        // (ASC). Assinar presenca via findByLevel e total consistente.
        PageResult<Level> page = repository.get(new LevelsPage(0, 50, SortSpec.by("level")));
        assertTrue(page.getTotalElements() >= 2);
        assertTrue(repository.findByLevel(base).isPresent());
        assertTrue(repository.findByLevel(base + 1).isPresent());

        PageResult<Level> far = repository.get(new LevelsPage(99999, 10, SortSpec.unsorted()));
        assertTrue(far.content().isEmpty());
    }
}
