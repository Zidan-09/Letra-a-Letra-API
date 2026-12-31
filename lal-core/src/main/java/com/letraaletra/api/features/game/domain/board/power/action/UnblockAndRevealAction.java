package com.letraaletra.api.features.game.domain.board.power.action;

import com.letraaletra.api.features.game.domain.event.Event;
import com.letraaletra.api.features.game.domain.state.GameState;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

public class UnblockAndRevealAction implements GameAction {
    private final UnblockCellAction unblock;
    private final RevealCellAction reveal;

    public UnblockAndRevealAction(UnblockCellAction unblock, RevealCellAction reveal) {
        this.unblock = unblock;
        this.reveal = reveal;
    }

    @Override
    public List<Event> execute(GameState state, UUID userId) {
        List<Event> unblockEvents = unblock.execute(state, userId);

        List<Event> revealEvents = reveal.execute(state, userId);

        return new ArrayList<>(Stream.concat(
                unblockEvents.stream(),
                revealEvents.stream()
        ).toList());
    }
}
