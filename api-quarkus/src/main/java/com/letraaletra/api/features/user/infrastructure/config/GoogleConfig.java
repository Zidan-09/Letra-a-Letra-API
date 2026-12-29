package com.letraaletra.api.features.user.infrastructure.config;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Collections;
import java.util.List;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code GoogleConfig} Spring:
 * mesma construcao do {@link GoogleIdTokenVerifier}, lendo a chave
 * Quarkus {@code app.security.oauth2.client.registration.google.client-id}.
 */
@ApplicationScoped
public class GoogleConfig {

    @ConfigProperty(name = "app.security.oauth2.client.registration.google.client-id")
    String clientId;

    @Produces
    @ApplicationScoped
    public GoogleIdTokenVerifier googleIdTokenVerifier() {
        return new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(),
                GsonFactory.getDefaultInstance()
        )
                .setAudience(Collections.singletonList(clientId))
                .setIssuers(List.of(
                        "https://accounts.google.com",
                        "accounts.google.com"
                ))
                .build();
    }
}
