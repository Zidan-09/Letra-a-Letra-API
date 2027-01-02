package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.command.MarkPlayerReadyActorCommand;
import com.letraaletra.api.features.game.domain.actor.result.MarkPlayerReadyResult;
import com.letraaletra.api.features.game.domain.preparation.port.PreparationTimeoutManager;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;
import com.letraaletra.api.shared.application.usecase.UseCase;

import java.util.concurrent.CompletableFuture;

public class MarkPlayerReadyUseCase implements UseCase<MarkPlayerReadyInput, MarkPlayerReadyOutput> {
    private final ActorManager<Game> actorManager;
    private final TurnTimeoutManager turnTimeoutManager;
    private final PreparationTimeoutManager preparationTimeoutManager;

    public MarkPlayerReadyUseCase(
            ActorManager<Game> actorManager,
            TurnTimeoutManager turnTimeoutManager,
            PreparationTimeoutManager preparationTimeoutManager
    ) {
        this.actorManager = actorManager;
        this.turnTimeoutManager = turnTimeoutManager;
        this.preparationTimeoutManager = preparationTimeoutManager;
    }

    @Override
    public MarkPlayerReadyOutput execute(MarkPlayerReadyInput input) {
        Actor actor = actorManager.get(input.gameId());

        CompletableFuture<MarkPlayerReadyResult> future = actor.enqueueCommand(
                new MarkPlayerReadyActorCommand(input.userId(), turnTimeoutManager)
        );

        MarkPlayerReadyResult result = future.join();

        if (result.startedNow() && preparationTimeoutManager != null) {
            preparationTimeoutManager.cancel(result.game());
        }

        return new MarkPlayerReadyOutput(
                result.game(),
                result.newlyReady(),
                result.startedNow(),
                result.startAt()
        );
    }
}
