package com.letraaletra.api.features.matchmaking.infrastructure.service;

import com.letraaletra.api.features.game.application.port.RoomCodeService;
import com.letraaletra.api.features.game.application.port.SelectThemeService;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.command.JoinGameActorCommand;
import com.letraaletra.api.features.game.domain.actor.command.PrepareMatchGameActorCommand;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.board.generator.BoardGenerator;
import com.letraaletra.api.features.game.domain.GameFactory;
import com.letraaletra.api.features.game.domain.preparation.port.PreparationTimeoutManager;
import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.game.domain.state.GameMode;
import com.letraaletra.api.features.matchmaking.application.port.GameAssemblerService;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingPair;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.game.application.port.Actor;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.queue.domain.QueueType;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@ApplicationScoped
public class MatchmakingAssembler implements GameAssemblerService {
    
    @jakarta.inject.Inject
    SelectThemeService themeService;
    
    @jakarta.inject.Inject
    RoomCodeService roomCodeService;
    
    @jakarta.inject.Inject
    UserRepository userRepository;
    
    @jakarta.inject.Inject
    GameRepository gameRepository;
    
    @jakarta.inject.Inject
    ActorManager<Game> actorManager;
    
    @jakarta.inject.Inject
    PreparationTimeoutManager preparationTimeoutManager;

    public Game create(
            MatchmakingPair users,
            QueueType queueType
    ) {
        List<User> userList = userRepository.findUsersById(
                List.of(users.first().userId(), users.second().userId())
        );

        User user1 = userList.stream()
                .filter(u -> u.getUserId().equals(users.first().userId()))
                .findFirst()
                .orElseThrow(UserNotFoundException::new);

        User user2 = userList.stream()
                .filter(u -> u.getUserId().equals(users.second().userId()))
                .findFirst()
                .orElseThrow(UserNotFoundException::new);

        String code = roomCodeService.generate();

        Game game = queueType.equals(QueueType.RANKING) ?
                GameFactory.rank(code) :
                GameFactory.match(code);

        actorManager.create(game.getId(), game);

        Actor actor = actorManager.get(game.getId());

        CompletableFuture<Game> future = actor.enqueueCommand(new JoinGameActorCommand(
                user1, users.first().session()
        ));

        future.join();

        future = actor.enqueueCommand(new JoinGameActorCommand(
                user2, users.second().session()
        ));

        future.join();

        List<String> words = themeService.select();

        GameMode mode = queueType.equals(QueueType.CASUAL) ?
                GameMode.NORMAL :
                GameMode.HARD;

        Board board = BoardGenerator.generate(words, mode);

        future = actor.enqueueCommand(new PrepareMatchGameActorCommand(board));

        game = future.join();

        preparationTimeoutManager.start(game);

        userRepository.saveAll(List.of(user1, user2));

        return game;
    }
}
