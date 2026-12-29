package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.session.UserSession;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.UserTransaction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fase 4: prova de {@code @Lock(PESSIMISTIC_WRITE)} (2 transacoes concorrentes):
 * a segunda transacao bloqueia ate a primeira confirmar. Sem timeout de lock
 * configurado, o Postgres serializa em {@code SELECT ... FOR UPDATE}.
 */
@QuarkusTest
@DisplayName("UserSession PESSIMISTIC_WRITE concorrencia (Quarkus/Postgres)")
class UserSessionLockConcurrencyTest {

    @Inject
    JpaUserSessionRepository repository;

    @Inject
    UserTransaction userTransaction;

    @Inject
    JpaUserRepository users;

    private UUID persistedUserId() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var user = com.letraaletra.api.features.user.domain.User.create(
                "lock_" + suffix, "lock_" + suffix + "@test.local", "hash", null);
        users.save(user);
        return user.getUserId();
    }

    @Test
    @DisplayName("segunda transacao espera a primeira liberar o lock")
    void pessimisticWrite_ShouldBlockSecondTransaction() throws Exception {
        UUID userId = persistedUserId();
        LocalDateTime now = LocalDateTime.now();
        repository.save(UserSession.create(userId, "hash-lock-" + userId, now, now.plusDays(90)));

        CountDownLatch firstLocked = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicReference<Throwable> firstError = new AtomicReference<>();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> first = executor.submit(() -> {
            try {
                userTransaction.begin();
                repository.findByUserIdForUpdate(userId);
                firstLocked.countDown();
                if (!releaseFirst.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("timeout aguardando liberacao");
                }
                userTransaction.commit();
            } catch (Throwable ex) {
                firstError.set(ex);
                try { userTransaction.rollback(); } catch (Exception ignored) { }
            }
        });

        try {
            assertTrue(firstLocked.await(10, TimeUnit.SECONDS), "primeira transacao nao adquiriu o lock");

            long start = System.nanoTime();
            Future<Boolean> second = executor.submit(() -> {
                userTransaction.begin();
                try {
                    var found = repository.findByUserIdForUpdate(userId);
                    userTransaction.commit();
                    return found.isPresent();
                } catch (Throwable ex) {
                    try { userTransaction.rollback(); } catch (Exception ignored) { }
                    throw ex;
                }
            });

            // Enquanto a primeira transacao segura o lock, a segunda deve bloquear.
            Thread.sleep(600);
            assertTrue(!second.isDone(), "segunda transacao deveria estar bloqueada pelo PESSIMISTIC_WRITE");

            releaseFirst.countDown();
            Boolean secondFound = second.get(10, TimeUnit.SECONDS);
            long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

            assertTrue(Boolean.TRUE.equals(secondFound));
            assertTrue(elapsedMillis >= 500, "segunda transacao nao aguardou o tempo esperado: " + elapsedMillis + "ms");
        } finally {
            releaseFirst.countDown();
            first.get(10, TimeUnit.SECONDS);
            executor.shutdownNow();
        }
        if (firstError.get() != null) {
            throw new AssertionError("primeira transacao falhou", firstError.get());
        }
    }
}
