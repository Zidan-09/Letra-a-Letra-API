package com.letraaletra.api.features.admin.infrastructure.websocket.broadcast;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.letraaletra.api.features.admin.application.port.AdminNotifier;
import com.letraaletra.api.features.admin.application.port.AdminSessionHandle;
import com.letraaletra.api.features.admin.application.port.AdminSessionRepository;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.LogWsResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.MetricsWsResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.WsAdminResponse;
import com.letraaletra.api.features.admin.infrastructure.websocket.InvalidWebsocketResponseException;
import io.quarkus.websockets.next.OpenConnections;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Port Quarkus (Fase 8) do {@code AdminBroadcastService} Spring.
 * Mesma semantica: valida {@link WsAdminResponse}, serializa com mapper
 * proprio (sem {@code eventId} injetado — paridade com o Spring, que nao
 * injeta eventId nos frames de admin) e envia para cada sessao aberta.
 * A conexao viva e resolvida por id via {@code OpenConnections}
 * (achado Fase 6: o proxy {@code @SessionScoped} nao sai do callback).
 */
@ApplicationScoped
public class AdminBroadcastService implements AdminNotifier {

    private static final Logger logger = Logger.getLogger(AdminBroadcastService.class);

    @Inject
    AdminSessionRepository adminSessionRepository;

    @Inject
    OpenConnections openConnections;

    private final ObjectMapper objectMapper = buildMapper();

    private static ObjectMapper buildMapper() {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        mapper.registerSubtypes(new NamedType(MetricsWsResponse.class, "METRICS"),
                new NamedType(LogWsResponse.class, "LOG"));
        return mapper;
    }

    @Override
    public void updateConsole(Object dto) {
        if (!(dto instanceof WsAdminResponse)) throw new InvalidWebsocketResponseException();

        adminSessionRepository.get().forEach(session -> {
            if (!session.isOpen()) return;

            try {
                String json = objectMapper.writeValueAsString(dto);
                send(session, json);
            } catch (Exception e) {
                logger.warnf("Error serializing message for admin: %s, error on logs", e.getMessage());
            }
        });
    }

    @Override
    public void updateMetrics(Object dto) {
        if (!(dto instanceof WsAdminResponse)) throw new InvalidWebsocketResponseException();

        adminSessionRepository.get().forEach(session -> {
            if (!session.isOpen()) return;

            try {
                String json = objectMapper.writeValueAsString(dto);
                send(session, json);
            } catch (Exception e) {
                logger.warnf("Error serializing message for admin: %s, error on metrics", e.getMessage());
            }
        });
    }

    private void send(AdminSessionHandle session, String json) {
        if (session == null || !session.isOpen()) return;

        try {
            openConnections.findByConnectionId(session.getId())
                    .filter(c -> !c.isClosed())
                    .ifPresent(c -> c.sendTextAndAwait(json));
        } catch (Exception e) {
            logger.warnf("Error sending message to %s: %s", session.getId(), e.getMessage());
        }
    }
}
