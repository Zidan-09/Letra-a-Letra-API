package com.letraaletra.api.features.queue.domain.repository;

import com.letraaletra.api.features.queue.domain.OnlineUser;

import java.util.Optional;
import java.util.UUID;

public interface FindOnQueue {
    Optional<OnlineUser> findOnQueue(UUID userId);
}
