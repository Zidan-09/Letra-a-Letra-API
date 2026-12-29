package com.letraaletra.api.features.matchmaking.infrastructure.service;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.matchmaking.application.port.MatchmakingSenderService;
import com.letraaletra.api.features.queue.domain.QueueType;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Stub temporario de {@code MatchmakingSenderService} ate a onda 5 (WS):
 * a implementacao real ({@code MatchmakingSender} Spring) envia
 * {@code MatchSuccessResponse}/{@code RankSuccessResponse} via
 * {@code WsMessageSender} (registry {@code /ws/game} com
 * {@code quarkus-websockets-next}, Fase 6/P18). Nenhuma notificacao e
 * entregue ate la. Substituir pela implementacao real na onda 5.
 */
@ApplicationScoped
public class NoopMatchmakingSender implements MatchmakingSenderService {

    @Override
    public void notify(Game game, QueueType type) {
    }
}
