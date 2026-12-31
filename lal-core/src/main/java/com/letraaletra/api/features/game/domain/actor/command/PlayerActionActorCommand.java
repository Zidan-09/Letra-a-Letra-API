package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.actor.result.PlayerActionResult;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.domain.event.Event;
import com.letraaletra.api.features.game.domain.event.StateEvent;
import com.letraaletra.api.features.game.domain.event.TurnPassedEvent;
import com.letraaletra.api.features.game.domain.exception.GameNotRunningException;
import com.letraaletra.api.features.game.domain.exception.SpectatorCanNotPlayException;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.player.domain.Player;
import com.letraaletra.api.features.game.domain.board.power.action.GameAction;
import com.letraaletra.api.features.player.domain.exception.NotYourTurnException;
import com.letraaletra.api.features.player.domain.exception.PlayerNotInGameException;
import com.letraaletra.api.features.game.domain.GameOver;
import com.letraaletra.api.features.game.domain.board.power.action.ImmunityPlayerAction;
import com.letraaletra.api.features.game.domain.board.power.action.UnfreezeAction;
import com.letraaletra.api.features.game.domain.state.GameState;
import com.letraaletra.api.features.player.domain.exception.PlayerIsFrozenException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class PlayerActionActorCommand implements ActorCommand<PlayerActionResult> {
    private final UUID userId;
    private final GameAction action;
    private final TurnTimeoutManager turnTimeoutManager;

    public PlayerActionActorCommand(
            UUID userId,
            GameAction action,
            TurnTimeoutManager turnTimeoutManager
    ) {
        this.userId = userId;
        this.action = action;
        this.turnTimeoutManager = turnTimeoutManager;
    }

    @Override
    public PlayerActionResult execute(Game game) {
        if (!(game.getGameStatus().equals(GameStatus.RUNNING)) || game.getGameState() == null) {
            throw new GameNotRunningException();
        }

        validatePlayer(userId, game);

        GameState state = game.getGameState();

        validateFreeze(state, userId, action);

        List<Event> executedEvents = action.execute(state, userId);

        List<Event> events = executedEvents == null ? new ArrayList<>() : new ArrayList<>(executedEvents);

        Optional<GameOver> gameOver = state.gameOverBecauseScore();

        if (gameOver.isPresent()) {
            if (game.getGameType().equals(GameType.CUSTOM)) {
                game.setGameStatus(GameStatus.WAITING);
            } else {
                game.setGameStatus(GameStatus.CLOSED);
            }

            return new PlayerActionResult(events, gameOver, game);
        }

        Player current;
        do {
            state.nextTurn(Instant.now());

            current = state.getPlayerOrThrow(state.currentPlayerTurn());

            if (current.canNotPlay()) {
                events.add(new Event(
                        StateEvent.TURN_PASSED,
                        new TurnPassedEvent(current.getUserId().toString())
                ));
            }

        } while (current.canNotPlay());

        updateTurnEnds(state, events.size());

        turnTimeoutManager.start(game);

        return new PlayerActionResult(events, gameOver, game);
    }

    private void validatePlayer(UUID userId, Game game) {
        Participant participant = game.getParticipants().getParticipantByUserId(userId);

        if (participant == null) {
            throw new PlayerNotInGameException();
        }

        if (participant.isSpectator()) {
            throw new SpectatorCanNotPlayException();
        }

        if (!participant.getUserId().equals(game.getGameState().currentPlayerTurn())) {
            throw new NotYourTurnException();
        }
    }

    private void validateFreeze(GameState state, UUID userId, GameAction action) {
        Player player = state.getPlayerOrThrow(userId);
        if (player.getActiveEffects().isFrozen() && !(action instanceof UnfreezeAction) && !(action instanceof ImmunityPlayerAction)) {
            throw new PlayerIsFrozenException();
        }
    }

    private void updateTurnEnds(GameState state, int qtyEvents) {
        Instant finalTime = Instant.now().plusSeconds(45 + (qtyEvents * 2L));

        state.setTurnEndsAt(finalTime);
    }
}
