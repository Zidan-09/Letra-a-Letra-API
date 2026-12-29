package com.letraaletra.api.features.admin.infrastructure.websocket;

import com.letraaletra.api.features.admin.application.port.AdminSessionRepository;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.letraaletra.api.shared.infrastructure.listener.ShutdownListener;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OpenConnections;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Port Quarkus (Fase 8) do {@code AdminWebSocketHandler} Spring (/ws/admin):
 * push-only — salva/remove a sessao admin no {@link AdminSessionRepository},
 * sem tratar mensagens inbound. O handshake e gateado por
 * {@link AdminWebSocketHandshakeCheck} (401 para nao-admin).
 */
@WebSocket(path = "/ws/admin", endpointId = AdminWebSocketEndpoint.ENDPOINT_ID)
public class AdminWebSocketEndpoint {

    public static final String ENDPOINT_ID = "admin-endpoint";

    private static final Logger logger = Logger.getLogger(AdminWebSocketEndpoint.class);

    @Inject
    WebSocketConnection connection;

    @Inject
    OpenConnections openConnections;

    @Inject
    AdminSessionRepository adminSessionRepository;

    @Inject
    TokenService tokenService;

    @Inject
    ShutdownListener shutdownListener;

    @OnOpen
    void onOpen() {
        String adminId = resolveAdminIdFromToken();
        if (adminId != null) {
            connection.userData().put(QuarkusAdminSessionHandle.ADMIN_ID_KEY, adminId);
        }

        adminSessionRepository.save(QuarkusAdminSessionHandle.of(connection, openConnections));
    }

    @OnClose
    void onClose() {
        if (shutdownListener.isShuttingDown()) {
            return;
        }

        try {
            adminSessionRepository.remove(QuarkusAdminSessionHandle.of(connection, openConnections));
        } catch (Exception e) {
            logger.warnf(e, "Error removing admin session %s: %s", connection.id(), e.getMessage());
        }
    }

    private String resolveAdminIdFromToken() {
        String query = connection.handshakeRequest().query();
        if (query == null) {
            return null;
        }
        String token = null;
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && "token".equals(kv[0])) {
                token = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                break;
            }
        }
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            TokenContent content = tokenService.getTokenContent(token);
            return Roles.ADMIN.equals(content.role()) ? content.id().toString() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
