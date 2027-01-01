package com.letraaletra.api.features.user.infrastructure.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.letraaletra.api.features.user.application.output.GoogleAuthData;
import com.letraaletra.api.features.user.application.port.GoogleTokenService;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.EmailNormalizer;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.security.GeneralSecurityException;

@ApplicationScoped
public class GoogleAuthTokenService implements GoogleTokenService {

    private static final Logger LOG = Logger.getLogger(GoogleAuthTokenService.class);

    @Inject
    GoogleIdTokenVerifier verifier;

    @Override
    public GoogleAuthData verify(String token) {
        try {
            GoogleIdToken idToken = verifier.verify(token);

            if (idToken == null) {
                throw new InvalidTokenException();
            }

            return new GoogleAuthData(
                    EmailNormalizer.normalize(idToken.getPayload().getEmail()),
                    idToken.getPayload().getSubject(),
                    Boolean.TRUE.equals(idToken.getPayload().getEmailVerified())
            );
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            LOG.warnf("Falha ao verificar ID token do Google: %s: %s",
                    e.getClass().getName(), e.getMessage());
            throw new InvalidTokenException();
        }
    }
}
