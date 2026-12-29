package com.letraaletra.api.features.matchmaking.infrastructure.scheduler;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.matchmaking.application.port.GameAssemblerService;
import com.letraaletra.api.features.matchmaking.application.port.MatchmakingSenderService;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingPair;
import com.letraaletra.api.features.queue.application.port.QueuePairProvider;
import com.letraaletra.api.features.queue.domain.QueueType;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import com.letraaletra.api.shared.application.port.OperationContext;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Port Quarkus do {@code MatchmakingScheduler} Spring (Fase 7, onda 4).
 * {@code @Scheduled(fixedDelay=10)} (10 ms) nao tem equivalente direto:
 * o Quarkus 3.20.3 rejeita {@code every("10ms")} com unidade sub-segundo.
 * Usa-se {@code every="1s"} nesta onda; a cadencia de 10 ms (risco P4) e
 * validada/ajustada na Fase 8. Mesmo corpo: falha do assembler reenfileira
 * o par (idem ao Spring).
 * {@code GameAssemblerService}/{@code MatchmakingSenderService} ainda sao
 * stubs ate a onda 5 (game/WS), entao o caminho feliz nao dispara antes disso.
 */
@ApplicationScoped
public class MatchmakingScheduler {

    private static final Logger logger = Logger.getLogger(MatchmakingScheduler.class);

    private static final String SOURCE_DETAIL = "MATCHMAKING_SCHEDULER";

    @Inject
    QueuePairProvider pairProvider;

    @Inject
    QueueRepository queueRepository;

    @Inject
    GameAssemblerService assembler;

    @Inject
    MatchmakingSenderService sender;

    @Inject
    BusinessAuditRecorder auditRecorder;

    @Inject
    OperationContext operationContext;

    @Scheduled(every = "1s")
    public void processQueue() {
        try {
            pairProvider.get().ifPresent(queueMatch ->
                    startGame(queueMatch.pair(), queueMatch.type()));
        } catch (Exception e) {
            logger.error("Error processing matchmaking", e);
        }
    }

    private void startGame(MatchmakingPair pair, QueueType type) {
        operationContext.runAsOperation(UUID.randomUUID(), null, () -> {
            Game game;
            try {
                game = assembler.create(pair, type);
            } catch (Exception e) {
                logger.warnf(e, "Matchmaking failed, requeueing users: queueType=%s, userIds=[%s, %s]",
                        type,
                        pair.first().userId(),
                        pair.second().userId()
                );
                requeuePair(pair, type);
                return;
            }

            logger.infof("Matchmaking game started: gameId=%s, queueType=%s",
                    game.getId(),
                    type
            );

            auditRecorder.record(AuditEvent.builder()
                    .category(AuditCategory.GAME)
                    .eventType(AuditEventType.MATCHMAKING_PAIRED)
                    .actor(AuditActor.system())
                    .resourceType(AuditResourceType.MATCH)
                    .resourceId(resolveMatchId(game))
                    .correlationId(game.getId().toString())
                    .sourceType(AuditSourceType.SCHEDULER)
                    .sourceDetail(SOURCE_DETAIL)
                    .metadata(Map.of(
                            "gameId", game.getId().toString(),
                            "queueType", type.name(),
                            "userIds", List.of(
                                    pair.first().userId().toString(),
                                    pair.second().userId().toString()
                            )
                    ))
                    .build());

            sender.notify(game, type);
        });
    }

    private void requeuePair(MatchmakingPair pair, QueueType type) {
        try {
            queueRepository.add(type, pair.first());
            queueRepository.add(type, pair.second());
        } catch (Exception e) {
            logger.errorf(e, "Failed to requeue users after matchmaking failure: queueType=%s, userIds=[%s, %s]",
                    type,
                    pair.first().userId(),
                    pair.second().userId()
            );
        }
    }

    private String resolveMatchId(Game game) {
        if (game.getGameState() == null || game.getGameState().getMatchId() == null) {
            return game.getId().toString();
        }

        return game.getGameState().getMatchId().toString();
    }
}
