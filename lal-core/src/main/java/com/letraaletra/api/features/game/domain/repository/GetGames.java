package com.letraaletra.api.features.game.domain.repository;

import com.letraaletra.api.features.game.domain.history.GameHistory;
import com.letraaletra.api.features.game.domain.GamesPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public interface GetGames {
    PageResult<GameHistory> get(GamesPage page);
}
