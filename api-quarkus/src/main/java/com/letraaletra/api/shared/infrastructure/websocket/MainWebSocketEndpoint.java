package com.letraaletra.api.shared.infrastructure.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.letraaletra.api.shared.domain.DomainException;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.letraaletra.api.shared.infrastructure.listener.ShutdownListener;
import com.letraaletra.api.shared.infrastructure.presentation.dto.request.WsRequest;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.ErrorWsResponse;
import io.quarkus.arc.Arc;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;

/**
 * Port Quarkus (Fase 7, onda 5) do {@code MainWebSocketEndpoint} Spring (handler /ws/game).
 * Handshake sempre permitido (paridade permitAll): sem token valido a sessao
 * fica sem userId e os frames sao descartados (0 frames, handshake 200).
 * Excecoes nunca escapam de {@code onText} (achado Fase 6): viram frame ERROR.
 */
@WebSocket(path = "/ws/game", endpointId = MainWebSocketEndpoint.ENDPOINT_ID)
public class MainWebSocketEndpoint {

    public static final String ENDPOINT_ID = "game-endpoint";

    private static final Logger logger = Logger.getLogger(MainWebSocketEndpoint.class);

    @Inject
    WebSocketConnection connection;

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Inject
    WsRequestRouter requestRouter;

    @Inject
    @Any
    jakarta.enterprise.inject.Instance<WsLifecycleListener> lifecycleListeners;

    @Inject
    WsUserDirectory userDirectory;

    @Inject
    WsMessageSender messageSender;

    @Inject
    TokenService tokenService;

    @Inject
    Validator validator;

    @Inject
    ShutdownListener shutdownListener;

    @Inject
    @jakarta.inject.Named("wsObjectMapper")
    ObjectMapper objectMapper;

    @OnOpen
    void onOpen() {
        String userId = resolveUserIdFromToken();
        if (userId != null) {
            connection.userData().put(WsSessionContext.USER_ID_KEY, userId);
        }

        WsSessionContext session = WsSessionContext.of(connection);
        connectionRegistry.save(session);

        if (!shutdownListener.isShuttingDown()) {
            for (WsLifecycleListener listener : lifecycleListeners) {
                try {
                    listener.onConnected(session);
                } catch (Exception e) {
                    logger.errorf(e, "WsLifecycleListener %s failed onConnected for session %s",
                            listener.getClass().getSimpleName(), connection.id());
                }
            }
        }
    }

    @OnClose
    void onClose() {
        if (shutdownListener.isShuttingDown()) {
            return;
        }

        WsSessionContext session = WsSessionContext.of(connection);
        connectionRegistry.remove(session);

        for (WsLifecycleListener listener : lifecycleListeners) {
            try {
                listener.onDisconnected(session);
            } catch (Exception e) {
                logger.errorf(e, "WsLifecycleListener %s failed onDisconnected for session %s",
                        listener.getClass().getSimpleName(), connection.id());
            }
        }
    }

    @OnTextMessage
    String onText(String text) {
        var requestContext = Arc.container().requestContext();
        boolean activatedLocally = false;
        if (!requestContext.isActive()) {
            requestContext.activate();
            activatedLocally = true;
        }

        try {
            WsSessionContext session = WsSessionContext.of(connection);
            handleText(session, text);
            return null;
        } catch (Exception e) {
            // Nunca deixar escapar: no websockets-next excecao no callback
            // produz apenas log + fecha o consumo, sem frame ao cliente.
            logger.warnf(e, "Unhandled error handling ws frame: %s", e.getMessage());
            return null;
        } finally {
            if (activatedLocally) {
                requestContext.deactivate();
            }
        }
    }

    private void handleText(WsSessionContext session, String payload) {
        String userIdStr = session.getUserId();
        UUID parsedUserId = parseUserId(userIdStr);

        if (parsedUserId == null) {
            logger.warnf("WebSocket session %s sent a message without a valid userId", session.getId());
            return;
        }

        boolean knownUser = userDirectory.exists(parsedUserId);

        WsRequest request;
        try {
            request = objectMapper.readValue(payload, WsRequest.class);

            Set<ConstraintViolation<WsRequest>> violations = validator.validate(request);
            if (!violations.isEmpty()) {
                throw new ConstraintViolationException(violations);
            }

            requestRouter.dispatch(request, session);
        } catch (Exception e) {
            sendError(e, parsedUserId, knownUser);
        }
    }

    private UUID parseUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(userId);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void sendError(Exception ex, UUID userId, boolean knownUser) {
        Throwable cause = ex;
        if (ex instanceof CompletionException && ex.getCause() != null) {
            cause = ex.getCause();
        }

        String message;
        if (cause instanceof DomainException appEx) {
            message = appEx.getMessage();
        } else {
            message = "an unexpected internal server error occurred";
        }

        if (knownUser) {
            messageSender.sendToUser(userId, new ErrorWsResponse(message));
        }
    }

    private String resolveUserIdFromToken() {
        String query = connection.handshakeRequest().query();
        if (query == null) {
            return null;
        }
        String token = null;
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && "token".equals(kv[0])) {
                token = java.net.URLDecoder.decode(kv[1], java.nio.charset.StandardCharsets.UTF_8);
                break;
            }
        }
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return tokenService.getTokenContent(token).id().toString();
        } catch (Exception e) {
            return null;
        }
    }
}
