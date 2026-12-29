package com.letraaletra.api.features.game.infrastructure.persistence.memory;

import com.letraaletra.api.features.game.application.input.FindActiveGameByRoomNameInput;
import com.letraaletra.api.features.game.application.input.GetActiveGamesInput;
import com.letraaletra.api.features.game.application.input.GetPublicGamesInput;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.application.port.GameQueryService;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Port Quarkus (opcao B) de {@code InMemoryGameQueryService} (Spring). */
@ApplicationScoped
public class InMemoryGameQueryService implements GameQueryService {
    private final ActorManager<Game> actorManager;

    @Inject
    public InMemoryGameQueryService(ActorManager<Game> actorManager) {
        this.actorManager = actorManager;
    }

    @Override
    public boolean existsByCode(String code) {
        return getGames()
                .anyMatch(game -> game.getCode().equals(code));
    }

    @Override
    public Optional<Game> findByCode(String code) {
        return getGames()
                .filter(game -> game.getCode().equals(code))
                .findFirst();
    }

    @Override
    public PageResult<Game> getPublic(GetPublicGamesInput input) {
        List<Game> games = getGames()
                .filter(game -> !game.getRoomSettings().isPrivateGame())
                .toList();

        int start = input.page() * input.size();
        int end = Math.min(start + input.size(), games.size());

        List<Game> content = start >= games.size()
                ? List.of()
                : games.subList(start, end);

        return new PageResult<>(content, games.size(), input.page(), input.size(), input.sort());
    }

    @Override
    public PageResult<Game> getAllActiveGames(GetActiveGamesInput input) {
        List<Game> games = getGames().toList();

        int start = input.page() * input.size();
        int end = Math.min(start + input.size(), games.size());

        List<Game> content = start >= games.size()
                ? List.of()
                : games.subList(start, end);

        return new PageResult<>(content, games.size(), input.page(), input.size(), input.sort());
    }

    @Override
    public PageResult<Game> searchActiveByRoomName(FindActiveGameByRoomNameInput input) {
        String search = input.roomName() == null ? "" : input.roomName().toLowerCase();

        List<Game> games = getGames()
                .filter(game -> game.getRoomName() != null
                        && game.getRoomName().toLowerCase().contains(search))
                .sorted((left, right) -> {
                    boolean leftPrefix = left.getRoomName().toLowerCase().startsWith(search);
                    boolean rightPrefix = right.getRoomName().toLowerCase().startsWith(search);
                    if (leftPrefix != rightPrefix) {
                        return leftPrefix ? -1 : 1;
                    }
                    return left.getRoomName().compareToIgnoreCase(right.getRoomName());
                })
                .toList();

        int start = input.page() * input.size();
        int end = Math.min(start + input.size(), games.size());

        List<Game> content = start >= games.size()
                ? List.of()
                : games.subList(start, end);

        return new PageResult<>(content, games.size(), input.page(), input.size(), input.sort());
    }

    private Stream<Game> getGames() {
        return actorManager.getAllActors().stream()
                .map(Actor::getGame);
    }
}
