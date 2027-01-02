package com.letraaletra.api.shared.infrastructure.websocket;

import com.letraaletra.api.shared.application.port.WsSessionCloser;
import io.quarkus.websockets.next.Connection;
import io.quarkus.websockets.next.OpenConnections;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Port Quarkus (Fase 7, onda 5) do {@code InMemoryWsConnectionRegistry} Spring.
 *
 * <p>Diferecias justificadas do original Spring:</p>
 * <ul>
 *   <li>Sem {@code ConcurrentWebSocketSessionDecorator} (10s/8192): o
 *   websockets-next 3.20.3 nao tem limite de pending messages; decisao
 *   do usuario na onda 5: buffer ilimitado via {@code sendTextAndAwait}
 *   (registrado no spike Fase 6). Cliente lento acumula em memoria.</li>
 *   <li>Guarda apenas ids (achado Fase 6: o proxy @SessionScoped nao pode
 *   ser usado fora do callback) e resolve conexoes vivas via
 *   {@link OpenConnections#findByConnectionId}.</li>
 *   <li>Sessao unica por usuario: nova conexao fecha a anterior (paridade).</li>
 * </ul>
 */
@ApplicationScoped
public class InMemoryWsConnectionRegistry implements WsConnectionRegistry, WsSessionCloser {

    @Inject
    OpenConnections openConnections;

    @Inject
    AfterCommitRunner afterCommitRunner;

    private final Map<String, String> sessionIdByUserId = new ConcurrentHashMap<>();
    private final Map<String, String> userIdBySessionId = new ConcurrentHashMap<>();
    private final Map<String, ReentrantLock> userLocks = new ConcurrentHashMap<>();

    private ReentrantLock lockFor(String userId) {
        return userLocks.computeIfAbsent(String.valueOf(userId), k -> new ReentrantLock());
    }

    @Override
    public void save(WsSessionContext session) {
        String sessionId = session.getId();
        String userId = session.getUserId();

        // Sessao anonima (handshake permitAll sem token valido): no Spring
        // ela era registrada no mapa por sessionId com userId null e
        // descartada nas mensagens. ConcurrentHashMap rejeita valor null:
        // nao registrar (o put com null lancava NPE no @OnOpen e o
        // websockets-next fechava a conexao com 1011 — paridade Fase 9).
        if (userId == null) {
            return;
        }

        ReentrantLock lock = lockFor(userId);
        lock.lock();
        try {
            String oldSessionId = sessionIdByUserId.put(userId, sessionId);

            if (oldSessionId != null && !oldSessionId.equals(sessionId)) {
                userIdBySessionId.remove(oldSessionId);
                openConnections.findByConnectionId(oldSessionId).ifPresent(old -> {
                    try {
                        if (!old.isClosed()) {
                            old.closeAndAwait();
                        }
                    } catch (Exception ignored) {
                    }
                });
            }

            userIdBySessionId.put(sessionId, userId);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<Connection> findByUserId(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        String sessionId = sessionIdByUserId.get(userId.toString());
        if (sessionId == null) {
            return Optional.empty();
        }
        return find(sessionId);
    }

    @Override
    public Optional<Connection> find(String sessionId) {
        if (sessionId == null) {
            return Optional.empty();
        }
        return openConnections.findByConnectionId(sessionId)
                .filter(c -> !c.isClosed())
                .map(Connection.class::cast);
    }

    @Override
    public void remove(WsSessionContext session) {
        String sessionId = session.getId();
        String userId = session.getUserId();

        if (userId == null) {
            userIdBySessionId.remove(sessionId);
            return;
        }

        ReentrantLock lock = lockFor(userId);
        lock.lock();
        try {
            userIdBySessionId.remove(sessionId);

            String current = sessionIdByUserId.get(userId);
            if (sessionId.equals(current)) {
                sessionIdByUserId.remove(userId);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public long playersOnline() {
        return userIdBySessionId.size();
    }

    @Override
    public boolean isOnline(UUID userID) {
        return findByUserId(userID).isPresent();
    }

    @Override
    public void closeByUserId(UUID userId) {
        if (userId == null) {
            return;
        }
        afterCommitRunner.run(() -> doCloseByUserId(userId));
    }

    private void doCloseByUserId(UUID userId) {
        findByUserId(userId).ifPresent(connection -> {
            try {
                if (!connection.isClosed()) {
                    connection.closeAndAwait();
                }
            } catch (Exception ignored) {
            }
        });
    }
}
