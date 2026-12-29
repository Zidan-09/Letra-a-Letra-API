package com.letraaletra.api.features.matchmaking.infrastructure.service;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.matchmaking.application.port.GameAssemblerService;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingPair;
import com.letraaletra.api.features.queue.domain.QueueType;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Stub temporario de {@code GameAssemblerService} ate a onda 5 (game):
 * a implementacao real ({@code MatchmakingAssembler} Spring) depende de
 * {@code SelectThemeService}, {@code RoomCodeService},
 * {@code TurnTimeoutManager} e {@code ActorManager<Game>} (game).
 * Falhar explicitamente preserva a semantica do scheduler: excecao capturada,
 * par reenfileirado. Substituir pela implementacao real na onda 5.
 */
@ApplicationScoped
public class NoopGameAssembler implements GameAssemblerService {

    @Override
    public Game create(MatchmakingPair pair, QueueType type) {
        throw new IllegalStateException("GameAssemblerService nao portado ate a onda 5 (game/atores)");
    }
}
