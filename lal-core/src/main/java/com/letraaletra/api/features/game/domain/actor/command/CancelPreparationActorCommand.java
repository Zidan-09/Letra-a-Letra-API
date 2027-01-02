package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.result.CancelPreparationResult;
import com.letraaletra.api.features.user.domain.User;

import java.util.List;

public class CancelPreparationActorCommand implements ActorCommand<CancelPreparationResult> {
    private final List<User> users;

    public CancelPreparationActorCommand(List<User> users) {
        this.users = users == null ? List.of() : List.copyOf(users);
    }

    @Override
    public CancelPreparationResult execute(Game game) {
        List<java.util.UUID> participantIds = game.getParticipants().getIds();

        boolean canceled = game.cancelPreparation();

        if (canceled) {
            users.forEach(user -> {
                if (participantIds.contains(user.getUserId())) {
                    user.leaveGame();
                }
            });
        }

        return new CancelPreparationResult(game, canceled, participantIds);
    }
}
