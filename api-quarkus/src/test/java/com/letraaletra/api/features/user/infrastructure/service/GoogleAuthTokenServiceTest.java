package com.letraaletra.api.features.user.infrastructure.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.letraaletra.api.features.user.application.output.GoogleAuthData;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Defesa do hotfix 2.3.3: qualquer falha da lib do Google (inclusive
 * IllegalArgumentException/RuntimeException de parsing, como o
 * checkArgument sem mensagem do JsonWebSignature.Parser em Native)
 * vira InvalidTokenException (401), nunca vaza como 400 generico.
 * Stub manual (Mockito ausente do classpath de testes do modulo).
 */
@DisplayName("GoogleAuthTokenService")
class GoogleAuthTokenServiceTest {

    private GoogleAuthTokenService service;

    @BeforeEach
    void setUp() {
        service = new GoogleAuthTokenService();
    }

    @Test
    @DisplayName("token rejeitado pela verificacao (null) vira InvalidTokenException")
    void nullResultShouldThrowInvalidToken() {
        service.verifier = stubReturning(null, null);

        assertThrows(InvalidTokenException.class, () -> service.verify("token-invalido"));
    }

    @Test
    @DisplayName("IllegalArgumentException da lib (checkArgument sem mensagem) vira InvalidTokenException")
    void illegalArgumentShouldThrowInvalidToken() {
        service.verifier = stubThrowing(new IllegalArgumentException());

        InvalidTokenException ex = assertThrows(InvalidTokenException.class,
                () -> service.verify("token-bem-formado"));
        assertEquals("the provided token is invalid", ex.getMessage());
    }

    @Test
    @DisplayName("RuntimeException de parsing da lib vira InvalidTokenException")
    void runtimeExceptionShouldThrowInvalidToken() {
        service.verifier = stubThrowing(new RuntimeException("falha de parsing"));

        assertThrows(InvalidTokenException.class, () -> service.verify("token-malformado"));
    }

    @Test
    @DisplayName("token valido devolve email normalizado, sub e emailVerified")
    void validTokenShouldReturnGoogleAuthData() {
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail("  USER@Example.COM ");
        payload.setSubject("google-sub-123");
        payload.setEmailVerified(Boolean.TRUE);
        service.verifier = stubReturning(null, payload);

        GoogleAuthData data = service.verify("token-valido");

        assertEquals("user@example.com", data.email());
        assertEquals("google-sub-123", data.googleId());
        assertTrue(data.emailVerified());
    }

    @Test
    @DisplayName("emailVerified null cai para false")
    void nullEmailVerifiedShouldBeFalse() {
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail("user@example.com");
        payload.setSubject("google-sub-123");
        service.verifier = stubReturning(null, payload);

        GoogleAuthData data = service.verify("token-valido");

        assertFalse(data.emailVerified());
    }

    private static GoogleIdTokenVerifier stubReturning(GoogleIdToken.Header header, GoogleIdToken.Payload payload) {
        return new GoogleIdTokenVerifier(new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList("test-client"))) {
            @Override
            public GoogleIdToken verify(String idToken) throws GeneralSecurityException, IOException {
                if (payload == null) {
                    return null;
                }
                return new GoogleIdToken(new GoogleIdToken.Header(), payload, new byte[0], new byte[0]);
            }
        };
    }

    private static GoogleIdTokenVerifier stubThrowing(RuntimeException failure) {
        return new GoogleIdTokenVerifier(new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList("test-client"))) {
            @Override
            public GoogleIdToken verify(String idToken) throws GeneralSecurityException, IOException {
                throw failure;
            }
        };
    }
}
