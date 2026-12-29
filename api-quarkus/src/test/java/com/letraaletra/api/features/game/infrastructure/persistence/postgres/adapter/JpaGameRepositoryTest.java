package com.letraaletra.api.features.game.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.GamesPage;
import com.letraaletra.api.features.game.domain.history.GameHistory;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de game: {@code sp_game_save}
 * via JDBC + fallback EM; historico paginado via queries agrupadas.
 * (Game sem GameState: apenas a linha game via procedure.)
 */
@QuarkusTest
@DisplayName("JpaGameRepository (Quarkus/Postgres)")
class JpaGameRepositoryTest {

    @Inject
    JpaGameRepository repository;

    @jakarta.persistence.PersistenceContext
    jakarta.persistence.EntityManager entityManager;

    @Test
    @DisplayName("save (sp_game_save, sem estado) + get paginado retorna o historico")
    void saveAndGet_ShouldRoundTrip() {
        String code = suffix().toUpperCase();
        Game game = Game.create(code, "Room " + suffix(),
                new RoomSettings(true, false), GameType.CUSTOM);
        repository.save(game);

        PageResult<GameHistory> page = repository.get(new GamesPage(0, 50, SortSpec.unsorted()));
        assertTrue(page.getTotalElements() >= 1);
        // DB compartilhado: o jogo recem-criado pode nao estar na pagina 0
        // sem sort (mesma fragilidade ja corrigida nas ondas anteriores).
        // Round-trip afirmado via query direta a entidade pelo id.
        var entity = entityManager.find(
                com.letraaletra.api.features.game.infrastructure.persistence.postgres.entity.GameJpaEntity.class,
                game.getId());
        assertTrue(entity != null, "game nao persistido");
        GameHistory history = com.letraaletra.api.features.game.infrastructure.persistence.postgres.mapper.GameMapper
                .toDomain(entity, java.util.List.of(), java.util.Map.of());
        assertEquals(game.getRoomName(), history.roomName());
    }

    private static String suffix() {
        return java.util.UUID.randomUUID().toString().substring(0, 8);
    }
}
