package com.letraaletra.api.features.game.infrastructure.persistence.postgres.adapter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GamesPage;
import com.letraaletra.api.features.game.domain.history.GameHistory;
import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.entity.GameJpaEntity;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.entity.MatchJpaEntity;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.entity.MatchPlayersJpaEntity;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.entity.MatchSpectatorsJpaEntity;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.mapper.GameMapper;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.mapper.MatchMapper;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.mapper.MatchPlayerMapper;
import com.letraaletra.api.features.game.infrastructure.persistence.postgres.mapper.MatchSpectatorMapper;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.player.domain.Player;
import com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaGameRepository} (Spring).
 * Procedure {@code sp_game_save} via JDBC com fallback EntityManager;
 * historico pagina via queries JPQL agrupadas (mesma semantica do Spring).
 */
@ApplicationScoped
public class JpaGameRepository implements GameRepository {

    private static final Set<String> ALLOWED_SORTS = Set.of("roomName", "status", "gameType");

    private final EntityManager entityManager;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Inject
    public JpaGameRepository(EntityManager entityManager, DataSource dataSource) {
        this.entityManager = entityManager;
        this.dataSource = dataSource;
    }

    @Override
    @Transactional
    public void save(Game game) {
        UUID matchId = null;
        String gameMode = null;
        Timestamp endedAt = null;
        String playersJson = null;
        String spectatorsJson = null;

        if (game.getGameState() != null) {
            matchId = game.getGameState().getMatchId();
            gameMode = game.getGameState().getBoard() != null
                    && game.getGameState().getBoard().gameMode() != null
                    ? game.getGameState().getBoard().gameMode().name() : null;
            if (!game.getGameStatus().equals(GameStatus.RUNNING)) {
                endedAt = Timestamp.valueOf(LocalDateTime.now());
            }
            List<Map<String, Object>> players = new ArrayList<>();
            for (Player player : game.getGameState().getPlayers().values()) {
                Map<String, Object> m = new HashMap<>();
                m.put("user_id", player.getUserId().toString());
                m.put("nickname", player.getNickname());
                m.put("score", player.getScore());
                m.put("is_winner", player.getScore() == 3);
                players.add(m);
            }
            try {
                playersJson = objectMapper.writeValueAsString(players);
            } catch (JsonProcessingException e) {
                throw new RuntimeException(e);
            }
            List<Map<String, Object>> spectators = new ArrayList<>();
            for (Participant spectator : game.getParticipants().getParticipants().stream()
                    .filter(Participant::isSpectator).toList()) {
                Map<String, Object> m = new HashMap<>();
                m.put("user_id", spectator.getUserId().toString());
                m.put("nickname", spectator.getNickname());
                spectators.add(m);
            }
            try {
                spectatorsJson = objectMapper.writeValueAsString(spectators);
            } catch (JsonProcessingException e) {
                throw new RuntimeException(e);
            }
        }

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareCall(
                     "CALL sp_game_save(?, ?, ?, ?, ?, ?, ?, ?::uuid, ?::varchar, ?::timestamp, ?::jsonb, ?::jsonb)")) {
            ps.setObject(1, game.getId());
            ps.setObject(2, game.getHostId());
            ps.setString(3, game.getRoomName());
            ps.setObject(4, game.getCreatedById());
            ps.setString(5, game.getCode());
            ps.setString(6, game.getGameType() != null ? game.getGameType().name() : null);
            ps.setString(7, game.getGameStatus() != null ? game.getGameStatus().name() : null);
            ps.setObject(8, matchId);
            ps.setString(9, gameMode);
            ps.setTimestamp(10, endedAt);
            ps.setString(11, playersJson);
            ps.setString(12, spectatorsJson);
            ps.execute();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                legacySave(game);
                return;
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private void legacySave(Game game) {
        GameJpaEntity entity = GameMapper.toEntity(game);
        GameJpaEntity managed = entityManager.find(GameJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
        if (game.getGameState() != null) {
            LocalDateTime endedAt = !game.getGameStatus().equals(GameStatus.RUNNING)
                    ? LocalDateTime.now() : null;
            MatchJpaEntity match = MatchMapper.toEntity(game.getGameState(), game.getId(), endedAt);
            MatchJpaEntity managedMatch = entityManager.find(MatchJpaEntity.class, match.getId());
            if (managedMatch == null) {
                entityManager.persist(match);
            } else {
                entityManager.merge(match);
            }
            for (Player player : game.getGameState().getPlayers().values()) {
                MatchPlayersJpaEntity playerEntity =
                        MatchPlayerMapper.toEntity(player, game.getGameState().getMatchId());
                MatchPlayersJpaEntity managedPlayer = entityManager.find(
                        MatchPlayersJpaEntity.class, playerEntity.getMatchPlayerId());
                if (managedPlayer == null) {
                    entityManager.persist(playerEntity);
                } else {
                    entityManager.merge(playerEntity);
                }
            }
            for (Participant spectator : game.getParticipants().getParticipants().stream()
                    .filter(Participant::isSpectator).toList()) {
                MatchSpectatorsJpaEntity spectatorEntity =
                        MatchSpectatorMapper.toEntity(spectator, game.getGameState().getMatchId());
                MatchSpectatorsJpaEntity managedSpectator = entityManager.find(
                        MatchSpectatorsJpaEntity.class, spectatorEntity.getMatchSpectatorId());
                if (managedSpectator == null) {
                    entityManager.persist(spectatorEntity);
                } else {
                    entityManager.merge(spectatorEntity);
                }
            }
        }
    }

    @Override
    public PageResult<GameHistory> get(GamesPage page) {
        var query = entityManager.createQuery(
                "SELECT g FROM GameJpaEntity g" + orderBy(page.sort()), GameJpaEntity.class);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<GameJpaEntity> games = query.getResultList();

        if (games.isEmpty()) {
            return new PageResult<>(List.of(), 0, page.page(), page.size(), page.sort());
        }

        List<UUID> gameIds = games.stream().map(GameJpaEntity::getId).toList();

        Map<UUID, List<MatchJpaEntity>> matchesByGame = entityManager.createQuery(
                        "SELECT m FROM MatchJpaEntity m WHERE m.gameId IN :ids", MatchJpaEntity.class)
                .setParameter("ids", gameIds)
                .getResultList().stream()
                .collect(Collectors.groupingBy(MatchJpaEntity::getGameId));

        List<UUID> matchIds = matchesByGame.values().stream()
                .flatMap(List::stream)
                .map(MatchJpaEntity::getId)
                .toList();

        Map<UUID, List<MatchPlayersJpaEntity>> playersByMatch = Map.of();
        Map<UUID, List<MatchSpectatorsJpaEntity>> spectatorsByMatch = Map.of();

        if (!matchIds.isEmpty()) {
            playersByMatch = entityManager.createQuery(
                            "SELECT p FROM MatchPlayersJpaEntity p WHERE p.matchPlayerId.matchId IN :ids",
                            MatchPlayersJpaEntity.class)
                    .setParameter("ids", matchIds)
                    .getResultList().stream()
                    .collect(Collectors.groupingBy(p -> p.getMatchPlayerId().getMatchId()));

            spectatorsByMatch = entityManager.createQuery(
                            "SELECT s FROM MatchSpectatorsJpaEntity s WHERE s.matchSpectatorId.matchId IN :ids",
                            MatchSpectatorsJpaEntity.class)
                    .setParameter("ids", matchIds)
                    .getResultList().stream()
                    .collect(Collectors.groupingBy(s -> s.getMatchSpectatorId().getMatchId()));
        }

        final Map<UUID, List<MatchPlayersJpaEntity>> players = playersByMatch;
        final Map<UUID, List<MatchSpectatorsJpaEntity>> spectators = spectatorsByMatch;

        List<GameHistory> content = games.stream()
                .map(game -> GameMapper.toDomain(
                        game,
                        matchesByGame.getOrDefault(game.getId(), List.of()),
                        players,
                        spectators))
                .toList();

        Long total = entityManager.createQuery("SELECT COUNT(g) FROM GameJpaEntity g", Long.class)
                .getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total,
                page.page(), page.size(), page.sort());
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
            parts.add("g." + order.getProperty() + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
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
