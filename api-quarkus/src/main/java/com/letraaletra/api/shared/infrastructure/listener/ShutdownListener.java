package com.letraaletra.api.shared.infrastructure.listener;

import io.quarkus.runtime.ShutdownEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * Equivalente Quarkus do {@code ShutdownListener} do app Spring
 * (`@EventListener ContextClosedEvent`): marca {@code shuttingDown}
 * quando o contexto fecha (shutdown do Quarkus).
 *
 * <p>O app Spring expoe o flag para o endpoint WebSocket; no esqueleto
 * Quarkus (Fase 3) o flag apenas existe e e testavel — os endpoints
 * WebSocket chegam na Fase 6.
 */
@ApplicationScoped
public class ShutdownListener {

    private volatile boolean shuttingDown = false;

    void onShutdown(@Observes ShutdownEvent event) {
        shuttingDown = true;
    }

    public boolean isShuttingDown() {
        return shuttingDown;
    }
}
