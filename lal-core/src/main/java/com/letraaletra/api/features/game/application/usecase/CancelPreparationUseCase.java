package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.features.game.application.input.CancelPreparationInput;
import com.letraaletra.api.features.game.application.output.CancelPreparationOutput;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.command.CancelPreparationActorCommand;
import com.letraaletra.api.features.game.domain.actor.result.CancelPreparationResult;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public class CancelPreparationUseCase implements UseCase<CancelPreparationInput, CancelPreparationOutput> {
    private final ActorManager<Game> actorManager;
    private final UserRepository userRepository;

    public CancelPreparationUseCase(
            ActorManager<Game> actorManager,
            UserRepository userRepository
    ) {
        this.actorManager = actorManager;
        this.userRepository = userRepository;
    }

    @Override
    public CancelPreparationOutput execute(CancelPreparationInput input) {
        Actor actor = actorManager.get(input.gameId());

        Game game = actor.getGame();

        List<User> users = userRepository.findUsersById(game.getParticipants().getIds());

        CompletableFuture<CancelPreparationResult> future = actor.enqueueCommand(
                new CancelPreparationActorCommand(users)
        );

        CancelPreparationResult result = future.join();

        if (result.canceled()) {
            userRepository.saveAll(users.stream()
                    .filter(user -> result.participantIds().contains(user.getUserId()))
                    .toList());
            actorManager.remove(result.game().getId());
        }

        return new CancelPreparationOutput(result.game(), result.canceled(), result.participantIds());
    }
}
