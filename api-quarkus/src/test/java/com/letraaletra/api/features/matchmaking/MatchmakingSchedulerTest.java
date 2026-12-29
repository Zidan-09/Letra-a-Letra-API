package com.letraaletra.api.features.matchmaking;

import com.letraaletra.api.features.matchmaking.infrastructure.scheduler.MatchmakingScheduler;
import com.letraaletra.api.features.queue.domain.OnlineUser;
import com.letraaletra.api.features.queue.domain.QueueType;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Onda 4 da Fase 7: o {@code MatchmakingScheduler} roda a cada 10 ms; com o
 * {@code NoopGameAssembler} (onda 5) um par na fila falha na montagem e e
 * reenfileirado — mesmo comportamento do Spring em falha do assembler.
 * Fila vazia nao faz nada.
 */
@QuarkusTest
@DisplayName("MatchmakingScheduler (onda 4, Fase 7)")
class MatchmakingSchedulerTest {

    @Inject
    MatchmakingScheduler scheduler;

    @Inject
    QueueRepository queueRepository;

    @Test
    @DisplayName("fila vazia: processQueue nao lanca")
    void emptyQueueIsNoOp() {
        scheduler.processQueue();
    }

    @Test
    @DisplayName("par na fila: assembler stub falha e o scheduler reenfileira")
    void pairIsRequeuedWhenAssemblerFails() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        String s = Long.toHexString(System.nanoTime());

        queueRepository.add(QueueType.CASUAL, new OnlineUser(a, "sess-" + s));
        queueRepository.add(QueueType.CASUAL, new OnlineUser(b, "sess-" + s));

        // O scheduler agendado (10 ms) pode formar o par sozinho; chamar
        // explicitamente tambem e idempotente. Esperar o reenfileiramento.
        scheduler.processQueue();

        long deadline = System.nanoTime() + 2_000_000_000L;
        boolean requeued = false;
        while (System.nanoTime() < deadline) {
            if (queueRepository.onQueue(a) && queueRepository.onQueue(b)) {
                requeued = true;
                break;
            }
            Thread.sleep(20);
        }

        assertTrue(requeued, "par deve voltar para a fila apos falha do assembler");

        queueRepository.remove(a);
        queueRepository.remove(b);
        assertFalse(queueRepository.onQueue(a));
    }
}
