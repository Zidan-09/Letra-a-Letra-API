package com.letraaletra.api.shared.infrastructure.scheduler;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Fase 8 (P4): o {@link FastLoopScheduler} roda a cadencia do Spring
 * ({@code fixedDelay=10} ms), que o quarkus-scheduler nao aceita.
 */
@QuarkusTest
@DisplayName("FastLoopScheduler (Fase 8, P4)")
class FastLoopSchedulerTest {

    @Inject
    FastLoopScheduler fastLoopScheduler;

    @Test
    @DisplayName("fixedDelay de 10 ms: dezenas de execucoes em 1 s")
    void runsAtTenMillisCadence() throws Exception {
        AtomicLong counter = new AtomicLong();

        fastLoopScheduler.scheduleWithFixedDelay(counter::incrementAndGet);

        long deadline = System.nanoTime() + 2_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (counter.get() >= 30) {
                break;
            }
            Thread.sleep(10);
        }

        if (counter.get() < 30) {
            fail("FastLoopScheduler nao atingiu a cadencia de 10 ms: " + counter.get());
        }
        assertTrue(counter.get() >= 30, "execucoes=" + counter.get());
    }
}
