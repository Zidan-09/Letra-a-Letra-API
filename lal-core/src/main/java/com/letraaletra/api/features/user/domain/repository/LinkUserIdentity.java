package com.letraaletra.api.features.user.domain.repository;

import java.util.UUID;

public interface LinkUserIdentity {
    boolean linkEmailPassword(UUID userId, String email, String passwordHash);

    boolean linkGoogle(UUID userId, String email, String googleId);
}
