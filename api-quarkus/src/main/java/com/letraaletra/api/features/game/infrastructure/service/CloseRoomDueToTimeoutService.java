package com.letraaletra.api.features.game.infrastructure.service;

import com.letraaletra.api.features.game.application.port.CloseRoomService;
import com.letraaletra.api.features.game.domain.room.CloseRoomResult;
import com.letraaletra.api.features.game.domain.actor.command.CloseGameActorCommand;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.room.RoomCloseReasons;
import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@ApplicationScoped
public class CloseRoomDueToTimeoutService implements CloseRoomService {
    
    @jakarta.inject.Inject
    UserRepository userRepository;
    
    @jakarta.inject.Inject
    ActorManager<Game> actorManager;
    
    @jakarta.inject.Inject
    GameRepository gameRepository;

    @Override
    public CloseRoomResult close(Game game) {
        Actor actor = actorManager.get(game.getId());

        CompletableFuture<Game> future = actor.enqueueCommand(new CloseGameActorCommand());

        game = future.join();

        List<UUID> participantIds = game.getParticipants().getIds();

        List<User> userList = userRepository.findUsersById(participantIds);

        userList.forEach(User::leaveGame);

        userRepository.saveAll(userList);
        actorManager.remove(game.getId());

        return new CloseRoomResult(
                game,
                "ROOM_CLOSED",
                RoomCloseReasons.INACTIVITY
        );
    }
}
