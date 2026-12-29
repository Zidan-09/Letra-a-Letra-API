package com.letraaletra.api.features.user.infrastructure.service;

import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.infrastructure.websocket.WsUserDirectory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;
import java.util.UUID;

/** Port Quarkus (Fase 7, onda 5) do {@code RepositoryWsUserDirectory} Spring. */
@ApplicationScoped
public class RepositoryWsUserDirectory implements WsUserDirectory {

    @Inject
    UserRepository userRepository;

    @Override
    public boolean exists(UUID userId) {
        return userRepository.exists(userId);
    }

    @Override
    public Optional<String> describe(UUID userId) {
        return userRepository.find(userId)
                .map(u -> String.format("%s (%s)", u.getUsername(), u.getUserId()));
    }
}
