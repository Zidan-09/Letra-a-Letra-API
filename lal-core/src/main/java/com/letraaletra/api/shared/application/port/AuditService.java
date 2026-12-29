package com.letraaletra.api.shared.application.port;

import org.slf4j.event.Level;

public interface AuditService {
    void admin(Level level, String message, Object... args);
    void game(Level level, String message, Object... args);

    /**
     * @param matchId may be {@code null} when no match is associated with the game event
     */
    void game(String gameId, String matchId, Level level, String message, Object... args);
}