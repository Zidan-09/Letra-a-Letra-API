package com.letraaletra.api.features.game.application.port;

import com.letraaletra.api.features.game.application.input.FindActiveGameByRoomNameInput;
import com.letraaletra.api.features.game.application.input.GetActiveGamesInput;
import com.letraaletra.api.features.game.application.input.GetPublicGamesInput;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.Optional;

public interface GameQueryService {
    Optional<Game> findByCode(String code);
    boolean existsByCode(String code);
    PageResult<Game> getAllActiveGames(GetActiveGamesInput input);
    PageResult<Game> getPublic(GetPublicGamesInput input);
    PageResult<Game> searchActiveByRoomName(FindActiveGameByRoomNameInput input);
}
