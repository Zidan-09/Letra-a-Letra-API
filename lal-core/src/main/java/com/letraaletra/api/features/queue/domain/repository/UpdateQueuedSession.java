package com.letraaletra.api.features.queue.domain.repository;

import java.util.UUID;

public interface UpdateQueuedSession {
    boolean updateSession(UUID userId, String session);
}
