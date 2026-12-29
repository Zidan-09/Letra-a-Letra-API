package com.letraaletra.api.shared.infrastructure.scheduler;

import io.quarkus.arc.Arc;
import io.quarkus.arc.ManagedContext;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Loop dedicado de 10 ms para os schedulers de {@code fixedDelay=10}
 * (Fase 8, risco P4): o {@code quarkus-scheduler} 3.20.3 rejeita
 * {@code every("10ms")} com unidade sub-segundo ("Invalid every()
 * expression"), divergindo dos 10 ms do Spring. Aqui um pool proprio
 * (um thread, como o {@code ThreadPoolTaskScheduler} do Spring) agenda
 * as tarefas a cada 10 ms; o corpo retomado e o metodo original.
 *
 * <p>Os managers com pool proprio ({@code ScheduledRoomTimeoutManager},
 * {@code DisconnectManager}) nao usam este loop — cada um mantem seu
 * {@code ScheduledExecutorService}, sem duplicar disparo.
 *
 * <p>Cada execucao roda com o CDI request context ativado (mesmo padrao de
 * {@code SecurityFilters}): {@code @Scheduled} do quarkus-scheduler ativa
 * contexto automaticamente e os corpos acessam EntityManager sem
 * {@code @Transactional} proprio (ex.: {@code findUsersById} do
 * {@code MatchmakingAssembler}); sem isso o loop falha com
 * {@code ContextNotActiveException} — verificavel apenas contra o JAR
 * empacotado (nos testes {@code @QuarkusTest} o contexto ja esta ativo).
 */
@ApplicationScoped
public class FastLoopScheduler {

    private static final long DELAY_MS = 10L;

    private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(1);

    /**
     * Agenda {@code task} repetidamente com {@code fixedDelay} de 10 ms
     * (equivalente ao {@code @Scheduled(fixedDelay=10)} Spring).
     */
    public void scheduleWithFixedDelay(Runnable task) {
        executor.scheduleWithFixedDelay(() -> {
            ManagedContext requestContext = Arc.container().requestContext();
            boolean activated = !requestContext.isActive();
            if (activated) {
                requestContext.activate();
            }
            try {
                task.run();
            } catch (Throwable ignored) {
                // corpo original ja trata suas excecoes; nunca derruba o loop.
            } finally {
                if (activated) {
                    requestContext.deactivate();
                }
            }
        }, 0, DELAY_MS, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
