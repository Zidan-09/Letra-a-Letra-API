package com.letraaletra.api.features.admin.infrastructure.websocket.broadcast;

import com.letraaletra.api.features.admin.application.port.AdminNotifier;
import com.letraaletra.api.features.admin.application.port.AdminSessionHandle;
import com.letraaletra.api.features.admin.application.port.AdminSessionRepository;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.WsAdminResponse;
import com.letraaletra.api.features.admin.infrastructure.websocket.InvalidWebsocketResponseException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class AdminBroadcastService implements AdminNotifier {
    private final AdminSessionRepository adminSessionRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final Logger logger = LoggerFactory.getLogger(AdminBroadcastService.class);

    @Override
    public void updateConsole(Object dto) {
        if (!(dto instanceof WsAdminResponse)) throw new InvalidWebsocketResponseException();

        adminSessionRepository.get().forEach(session -> {
            if (!session.isOpen()) return;

            try {
                String json = objectMapper.writeValueAsString(dto);
                send(session, json);
            } catch (Exception e) {
                logger.warn("Error serializing message for admin: {}, error on logs", e.getMessage());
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
                logger.warn("Error serializing message for admin: {}, error on metrics", e.getMessage());
            }
        });
    }

    private void send(AdminSessionHandle session, String json) {
        if (session == null || !session.isOpen()) return;

        try {
            session.sendText(json);

        } catch (IllegalStateException e) {
            logger.warn("Error sending message to {}: {}",
                    session.getId(),
                    e.getMessage()
            );
        }
    }
}
