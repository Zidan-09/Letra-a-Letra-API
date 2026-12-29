package com.letraaletra.api.features.admin.infrastructure.persistence.memory;

import com.letraaletra.api.features.admin.application.port.AdminSessionHandle;
import com.letraaletra.api.features.admin.application.port.AdminSessionRepository;
import com.letraaletra.api.features.admin.infrastructure.websocket.SpringAdminSessionHandle;
import org.springframework.stereotype.Repository;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Repository
public class InMemoryAdminSessionRepository implements AdminSessionRepository {
    private final Map<String, AdminSessionHandle> sessionsBySessionId = new ConcurrentHashMap<>();
    private final Map<String, String> sessionIdByAdminId = new ConcurrentHashMap<>();
    private final Map<String, ReentrantLock> userLocks = new ConcurrentHashMap<>();

    @Override
    public void save(AdminSessionHandle handle) {
        WebSocketSession decorated;
        AdminSessionHandle stored;

        if (handle instanceof SpringAdminSessionHandle springHandle) {
            decorated = new ConcurrentWebSocketSessionDecorator(springHandle.session(), 10_000, 8192);
            stored = new SpringAdminSessionHandle(decorated);
        } else {
            decorated = null;
            stored = handle;
        }

        String sessionId = stored.getId();
        String adminId = (String) handle.getAttributes().get("adminId");

        ReentrantLock lock = lockFor(adminId);
        lock.lock();

        try {
            String oldSessionId = sessionIdByAdminId.put(adminId, sessionId);

            if (oldSessionId != null && !oldSessionId.equals(sessionId)) {
                AdminSessionHandle oldSession = sessionsBySessionId.remove(oldSessionId);

                if (oldSession != null) {
                    try {
                        if (oldSession.isOpen()) {
                            oldSession.close();
                        }
                    } catch (Exception ignored) {}
                }
            }

            sessionsBySessionId.put(sessionId, stored);

        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<AdminSessionHandle> find(String sessionId) {
        return Optional.ofNullable(sessionsBySessionId.get(sessionId));
    }

    @Override
    public Optional<AdminSessionHandle> findByAdminId(UUID adminId) {
        String sessionId = sessionIdByAdminId.get(adminId.toString());

        if (sessionId == null) return Optional.empty();

        return Optional.ofNullable(sessionsBySessionId.get(sessionId));
    }

    @Override
    public List<AdminSessionHandle> get() {
        return sessionsBySessionId.values()
                .stream().toList();
    }

    @Override
    public void remove(AdminSessionHandle session) {
        String sessionId = session.getId();
        String adminId = (String) session.getAttributes().get("adminId");

        if (adminId == null) {
            sessionsBySessionId.remove(sessionId);
            return;
        }

        ReentrantLock lock = lockFor(adminId);
        lock.lock();

        try {
            sessionsBySessionId.remove(sessionId);

            String current = sessionIdByAdminId.get(adminId);
            if (sessionId.equals(current)) {
                sessionIdByAdminId.remove(adminId);
            }

        } finally {
            lock.unlock();
        }
    }

    private ReentrantLock lockFor(String userId) {
        return userLocks.computeIfAbsent(userId, k -> new ReentrantLock());
    }
}
