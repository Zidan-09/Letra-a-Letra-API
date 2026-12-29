package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.output.GetApplicationStatusOutput;
import com.letraaletra.api.features.admin.application.port.ApplicationStatusService;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.game.application.port.ActorManager;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Port Quarkus de {@code GetApplicationStatusService} (Spring).
 * {@code @Transactional} porque {@code countUsers()} usa EntityManager;
 * chamado a partir do scheduler (worker thread), sem {@code @Blocking}.
 */
@ApplicationScoped
public class GetApplicationStatusService implements ApplicationStatusService {

    @Inject
    UserRepository userRepository;

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Inject
    ActorManager<Game> actorManager;

    @Override
    @Transactional
    public GetApplicationStatusOutput handle() {
        long players = userRepository.countUsers();
        long online = connectionRegistry.playersOnline();
        long games = actorManager.count();

        return new GetApplicationStatusOutput(
                players,
                online,
                games
        );
    }
}
