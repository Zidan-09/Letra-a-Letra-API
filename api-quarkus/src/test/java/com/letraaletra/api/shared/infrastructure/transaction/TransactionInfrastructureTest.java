package com.letraaletra.api.shared.infrastructure.transaction;

import com.letraaletra.api.features.user.domain.session.UserSession;
import com.letraaletra.api.features.user.domain.session.repository.UserSessionRepository;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.UserTransaction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fase 4: TransactionExecutor (Narayana) + AfterCommitRunner
 * (TransactionSynchronizationRegistry): commit-on-exception/rollback e
 * execucao pos-commit.
 */
@QuarkusTest
@DisplayName("Transaction infrastructure (Quarkus/Narayana)")
class TransactionInfrastructureTest {

    @Inject
    TransactionalExecutorService transactions;

    @Inject
    UserSessionRepository sessions;

    @Inject
    UserTransaction userTransaction;

    @Inject
    AfterCommitRunner afterCommitRunner;

    @Inject
    com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository users;

    private UUID persistedUserId() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var user = com.letraaletra.api.features.user.domain.User.create(
                "tx_" + suffix, "tx_" + suffix + "@test.local", "hash", null);
        users.save(user);
        return user.getUserId();
    }

    @Test
    @DisplayName("TransactionExecutor comita no sucesso")
    void execute_ShouldCommitOnSuccess() {
        UUID userId = persistedUserId();
        LocalDateTime now = LocalDateTime.now();
        transactions.execute(() -> {
            sessions.save(UserSession.create(userId, "hash-commit-" + userId, now, now.plusDays(90)));
            return null;
        });
        assertTrue(sessions.findByUserId(userId).isPresent());
    }

    @Test
    @DisplayName("TransactionExecutor faz rollback quando a action lanca excecao (rollback/commit-on-exception)")
    void execute_ShouldRollbackOnException() {
        UUID userId = persistedUserId();
        LocalDateTime now = LocalDateTime.now();
        assertThrows(IllegalStateException.class, () ->
                transactions.execute(() -> {
                    sessions.save(UserSession.create(userId, "hash-rollback-" + userId, now, now.plusDays(90)));
                    throw new IllegalStateException("falha proposital");
                }));
        assertTrue(sessions.findByUserId(userId).isEmpty());
    }

    @Test
    @DisplayName("AfterCommitRunner roda apenas apos commit (e roda ja sem transacao)")
    void afterCommitRunner_ShouldRunAfterCommit() throws Exception {
        AtomicBoolean ran = new AtomicBoolean(false);

        userTransaction.begin();
        afterCommitRunner.run(() -> ran.set(true));
        assertFalse(ran.get(), "naio deveria rodar antes do commit");
        userTransaction.commit();
        assertTrue(ran.get());

        AtomicBoolean ranWithoutTx = new AtomicBoolean(false);
        afterCommitRunner.run(() -> ranWithoutTx.set(true));
        assertTrue(ranWithoutTx.get());
    }
}
