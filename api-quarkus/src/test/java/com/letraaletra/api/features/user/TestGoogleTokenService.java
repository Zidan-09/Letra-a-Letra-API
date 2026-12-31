package com.letraaletra.api.features.user;

import com.letraaletra.api.features.user.application.output.GoogleAuthData;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.EmailNormalizer;
import com.letraaletra.api.features.user.application.port.GoogleTokenService;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

@Alternative
@Priority(1)
@ApplicationScoped
public class TestGoogleTokenService implements GoogleTokenService {

    public static final String VALID_PREFIX = "test-google-token:";

    @Override
    public GoogleAuthData verify(String token) {
        if (token == null || !token.startsWith(VALID_PREFIX)) {
            throw new InvalidTokenException();
        }
        String payload = token.substring(VALID_PREFIX.length());
        String[] parts = payload.split(";", -1);
        if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new InvalidTokenException();
        }
        boolean emailVerified = parts.length < 3 || !"false".equals(parts[2]);
        return new GoogleAuthData(EmailNormalizer.normalize(parts[0]), parts[1], emailVerified);
    }
}
