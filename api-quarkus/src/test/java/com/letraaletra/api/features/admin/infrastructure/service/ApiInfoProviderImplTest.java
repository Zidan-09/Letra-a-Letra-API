package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unitario do provider de informacoes estaticas da API: montagem do output
 * a partir das fontes injetadas e cache/fail-soft da versao do banco.
 * Sem Mockito (ausente do classpath de testes do modulo): usa o
 * {@link RuntimeMXBean} real da JVM de teste.
 */
@DisplayName("ApiInfoProviderImpl Unit Tests")
class ApiInfoProviderImplTest {

    private ApiInfoProviderImpl provider(Supplier<String> databaseVersion) {
        return new ApiInfoProviderImpl(
                "api", "1.2.0-SNAPSHOT", "3.20.3", "test", "postgresql", "Linux",
                ManagementFactory.getRuntimeMXBean(), databaseVersion);
    }

    @Test
    @DisplayName("handle monta o output a partir das fontes injetadas")
    void handleBuildsOutputFromInjectedSources() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        ApiInfoProviderImpl provider = provider(() -> "16.4");

        GetApiInfoOutput output = provider.handle();

        assertEquals("api", output.name());
        assertEquals("1.2.0-SNAPSHOT", output.version());
        assertEquals("test", output.environment());
        assertEquals("Quarkus", output.frameworkName());
        assertEquals("3.20.3", output.frameworkVersion());
        assertTrue(output.javaVersion().startsWith("21"));
        assertEquals("postgresql", output.databaseEngine());
        assertEquals("16.4", output.databaseVersion());
        assertEquals(Instant.ofEpochMilli(runtime.getStartTime()), output.startedAt());
        assertEquals(runtime.getUptime() / 1000, output.uptimeSeconds());
        assertEquals("Linux", output.operatingSystem());
    }

    @Test
    @DisplayName("versao do banco e consultada uma unica vez e cacheada")
    void databaseVersionIsResolvedOnceAndCached() {
        AtomicInteger calls = new AtomicInteger();
        Supplier<String> counting = () -> {
            calls.incrementAndGet();
            return "16.4";
        };
        ApiInfoProviderImpl provider = provider(counting);

        provider.handle();
        provider.handle();
        provider.handle();

        assertEquals(1, calls.get());
    }

    @Test
    @DisplayName("falha ao obter a versao do banco resulta em null (fail-soft)")
    void databaseVersionFailureYieldsNull() {
        ApiInfoProviderImpl provider = provider(() -> {
            throw new RuntimeException("db down");
        });

        GetApiInfoOutput output = provider.handle();

        assertNull(output.databaseVersion());
        assertNotNull(output.name());
        assertFalse(output.version().isBlank());
    }
}
