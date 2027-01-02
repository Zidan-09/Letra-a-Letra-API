package com.letraaletra.api.features.game.domain.preparation.port;

import com.letraaletra.api.features.game.domain.Game;

public interface PreparationTimeoutManager {
    void start(Game game);

    void cancel(Game game);
}
