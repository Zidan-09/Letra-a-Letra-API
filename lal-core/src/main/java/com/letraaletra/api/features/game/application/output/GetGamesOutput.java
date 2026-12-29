package com.letraaletra.api.features.game.application.output;

import com.letraaletra.api.features.game.domain.history.GameHistory;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record GetGamesOutput(
        PageResult<GameHistory> games
) {
}
