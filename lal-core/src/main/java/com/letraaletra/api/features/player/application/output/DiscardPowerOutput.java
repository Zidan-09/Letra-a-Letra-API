package com.letraaletra.api.features.player.application.output;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.event.Event;

import java.util.List;

public record DiscardPowerOutput(
        Game game,
        List<Event> events
) {
}
