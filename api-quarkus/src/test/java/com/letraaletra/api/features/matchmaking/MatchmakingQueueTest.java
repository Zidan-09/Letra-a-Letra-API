package com.letraaletra.api.features.matchmaking;

import com.letraaletra.api.features.game.domain.state.GameMode;
import com.letraaletra.api.features.matchmaking.application.input.ExitMatchmakingQueueInput;
import com.letraaletra.api.features.matchmaking.application.input.JoinMatchmakingInput;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper.ExitMatchmakingMapper;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper.JoinMatchmakingMapper;
import com.letraaletra.api.features.queue.domain.OnlineUser;
import com.letraaletra.api.features.queue.domain.exception.UserAlreadyOnQueueException;
import com.letraaletra.api.features.queue.domain.exception.UserIsNotOnQueueException;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import com.letraaletra.api.features.ranking.application.input.ExitRankingQueueInput;
import com.letraaletra.api.features.ranking.application.input.JoinRankingInput;
import com.letraaletra.api.features.ranking.infrastructure.presentation.mapper.ExitRankingMapper;
import com.letraaletra.api.features.ranking.infrastructure.presentation.mapper.JoinRankingMapper;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.security.PasswordService;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Onda 4 da Fase 7 (queue/matchmaking/ranking sem HTTP): join/exit das filas
 * CASUAL e RANKING via os use cases CDI de {@code MatchmakingConfig}/
 * {@code RankingConfig} contra o {@code InMemoryQueueRepository} real.
 * Usuarios persistidos no Postgres compartilhado (sem rollback).
 */
@QuarkusTest
@DisplayName("Matchmaking/ranking queue wiring (onda 4, Fase 7)")
class MatchmakingQueueTest {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<JoinMatchmakingInput, Void> joinMatchmakingQueueUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ExitMatchmakingQueueInput, Void> exitMatchmakingQueueUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<JoinRankingInput, Void> joinRankingUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ExitRankingQueueInput, Void> exitRankingQueueUseCase;

    @Inject
    QueueRepository queueRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    private String suffix() {
        return Long.toHexString(System.nanoTime()).substring(0, 6);
    }

    private User persistedUser(String username) {
        User user = User.create(username, username + "@t.local", passwordService.hash("pw-" + suffix()), null);
        userRepository.save(user);
        return user;
    }

    @Test
    @DisplayName("join casual -> ja na fila -> exit; saida da fila por exit")
    void casualJoinExitLifecycle() {
        User a = persistedUser("mq" + suffix());
        User b = persistedUser("mq" + suffix());
        String s = suffix();

        joinMatchmakingQueueUseCase.execute(JoinMatchmakingMapper.toInput(a.getUserId(), "sess-" + s, GameMode.NORMAL));
        assertTrue(queueRepository.onQueue(a.getUserId()));

        assertThrows(UserAlreadyOnQueueException.class, () ->
                joinMatchmakingQueueUseCase.execute(JoinMatchmakingMapper.toInput(a.getUserId(), "sess-" + s, GameMode.NORMAL)));

        joinMatchmakingQueueUseCase.execute(JoinMatchmakingMapper.toInput(b.getUserId(), "sess-" + s, GameMode.NORMAL));

        // exit de A: B fica sozinho (o MatchmakingScheduler de 10 ms, Fase 8,
        // pode formar o par A+B a qualquer momento apos o join de B; nesse
        // caso o exit lanca UserIsNotOnQueue porque o par ja saiu da fila)
        if (queueRepository.onQueue(a.getUserId())) {
            try {
                exitMatchmakingQueueUseCase.execute(ExitMatchmakingMapper.toInput(a.getUserId()));
            } catch (UserIsNotOnQueueException expected) {
                // scheduler formou o par antes do exit
            }
        }
        assertFalse(queueRepository.onQueue(a.getUserId()));

        assertThrows(UserIsNotOnQueueException.class, () ->
                exitMatchmakingQueueUseCase.execute(ExitMatchmakingMapper.toInput(a.getUserId())));

        if (queueRepository.onQueue(b.getUserId())) {
            try {
                exitMatchmakingQueueUseCase.execute(ExitMatchmakingMapper.toInput(b.getUserId()));
            } catch (UserIsNotOnQueueException expected) {
                // scheduler formou o par antes do exit
            }
        }
        assertFalse(queueRepository.onQueue(b.getUserId()));
    }

    @Test
    @DisplayName("join ranking em par -> sai da fila (pollPair ou scheduler 10 ms)")
    void rankingJoinPollPair() throws Exception {
        User a = persistedUser("rq" + suffix());
        User b = persistedUser("rq" + suffix());
        String s = suffix();

        joinRankingUseCase.execute(JoinRankingMapper.toInput(a.getUserId(), "sess-r" + s));
        joinRankingUseCase.execute(JoinRankingMapper.toInput(b.getUserId(), "sess-r" + s));

        // O MatchmakingScheduler (loop de 10 ms, Fase 8) pode formar o par
        // antes do pollPair manual; em qualquer caso ambos saem da fila.
        long deadline = System.nanoTime() + 2_000_000_000L;
        boolean left = false;
        while (System.nanoTime() < deadline) {
            if (!queueRepository.onQueue(a.getUserId()) && !queueRepository.onQueue(b.getUserId())) {
                left = true;
                break;
            }
            Thread.sleep(10);
        }
        assertTrue(left, "par ranking deveria sair da fila (poll ou scheduler)");
    }

    @Test
    @DisplayName("exit sem estar na fila -> UserIsNotOnQueueException (ranking)")
    void rankingExitWithoutQueue() {
        User user = persistedUser("rx" + suffix());

        assertThrows(UserIsNotOnQueueException.class, () ->
                exitRankingQueueUseCase.execute(ExitRankingMapper.toInput(user.getUserId())));
    }

    @Test
    @DisplayName("join de usuario inexistente -> UserNotFoundException")
    void joinUnknownUser() {
        UUID ghost = UUID.randomUUID();

        assertThrows(com.letraaletra.api.features.user.domain.exception.UserNotFoundException.class, () ->
                joinMatchmakingQueueUseCase.execute(
                        JoinMatchmakingMapper.toInput(ghost, "sess-ghost", GameMode.NORMAL)));
    }

    @Test
    @DisplayName("mappers WS join/exit montam inputs esperados")
    void mappersBuildInputs() {
        UUID userId = UUID.randomUUID();

        JoinMatchmakingInput join = JoinMatchmakingMapper.toInput(userId, "sess-x", GameMode.HARD);
        assertEquals(new OnlineUser(userId, "sess-x"), join.onlineUser());
        assertEquals(GameMode.HARD, join.gameMode());
        assertEquals("SEARCHING", JoinMatchmakingMapper.toResponse().status().name());

        assertEquals(userId, ExitMatchmakingMapper.toInput(userId).userId());

        JoinRankingInput ranking = JoinRankingMapper.toInput(userId, "sess-y");
        assertEquals(new OnlineUser(userId, "sess-y"), ranking.onlineUser());
        assertEquals("SEARCHING", JoinRankingMapper.toResponse().status().name());
        assertEquals(userId, ExitRankingMapper.toInput(userId).userId());
    }
}
