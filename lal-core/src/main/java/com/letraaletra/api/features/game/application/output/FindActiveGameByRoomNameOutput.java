package com.letraaletra.api.features.game.application.output;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record FindActiveGameByRoomNameOutput(
        PageResult<Game> games
) {
}
