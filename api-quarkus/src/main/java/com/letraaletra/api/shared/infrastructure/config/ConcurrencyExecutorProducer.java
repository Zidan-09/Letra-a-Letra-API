package com.letraaletra.api.shared.infrastructure.config;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Port Quarkus (opcao B) de {@code ConcurrencyExecutorConfig} (Spring):
 * mesmos parametros do pool (cores = processors, max = 2x, 60s, fila 10k,
 * CallerRunsPolicy).
 */
@ApplicationScoped
public class ConcurrencyExecutorProducer {

    @Produces
    @Alternative
    @Priority(1)
    public ExecutorService executorService() {
        return new ThreadPoolExecutor(
                Runtime.getRuntime().availableProcessors(),
                Runtime.getRuntime().availableProcessors() * 2,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(10_000),
                new ThreadPoolExecutor.CallerRunsPolicy()
        );
    }
}
