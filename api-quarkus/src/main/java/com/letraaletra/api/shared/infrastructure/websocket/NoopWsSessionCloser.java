package com.letraaletra.api.shared.infrastructure.websocket;

import com.letraaletra.api.shared.application.port.WsSessionCloser;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/**
 * Stub no-op ate a onda 5 (GameWebSocket): nao ha sessoes WebSocket no
 * Quarkus ainda, entao nao ha nada para fechar. Substituido pelo
 * registry real quando /ws/game for portado.
 */
@ApplicationScoped
public class NoopWsSessionCloser implements WsSessionCloser {

    @Override
    public void closeByUserId(UUID userId) {
        // sem sessoes WS ativas antes da onda 5
    }
}
