package com.letraaletra.api.features.admin.infrastructure.websocket;

import com.letraaletra.api.features.admin.application.port.AdminSessionHandle;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

public final class SpringAdminSessionHandle implements AdminSessionHandle {

    private final WebSocketSession session;

    public SpringAdminSessionHandle(WebSocketSession session) {
        this.session = Objects.requireNonNull(session, "session");
    }

    public WebSocketSession session() {
        return session;
    }

    @Override
    public String getId() {
        return session.getId();
    }

    @Override
    public Map<String, Object> getAttributes() {
        return session.getAttributes();
    }

    @Override
    public boolean isOpen() {
        return session.isOpen();
    }

    @Override
    public void sendText(String text) {
        try {
            session.sendMessage(new TextMessage(text));
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
