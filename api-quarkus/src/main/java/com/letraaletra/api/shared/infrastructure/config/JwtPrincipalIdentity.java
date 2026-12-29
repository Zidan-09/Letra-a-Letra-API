package com.letraaletra.api.shared.infrastructure.config;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import io.quarkus.security.credential.Credential;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;

import java.security.Permission;
import java.security.Principal;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Identidade Quarkus cujo principal e o {@link AuthenticatedUser} do dominio
 * (mesmo objeto que o JwtAuthenticationFilter Spring punha no SecurityContext).
 * Sem builder publico estavel nesta versao, implementa a interface SPI.
 */
final class JwtPrincipalIdentity implements SecurityIdentity {

    private final AuthenticatedUser principal;
    private final Set<String> roles;

    JwtPrincipalIdentity(AuthenticatedUser principal) {
        this.principal = principal;
        this.roles = principal.isAdmin() ? Set.of("ADMIN") : Set.of("USER");
    }

    @Override
    public Principal getPrincipal() {
        return () -> principal.name();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Principal> T getPrincipal(Class<T> principalClass) {
        if (principalClass.isInstance(principal)) {
            return principalClass.cast(principal);
        }
        return SecurityIdentity.super.getPrincipal(principalClass);
    }

    public AuthenticatedUser authenticatedUser() {
        return principal;
    }

    @Override
    public boolean isAnonymous() {
        return false;
    }

    @Override
    public Set<String> getRoles() {
        return roles;
    }

    @Override
    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    @Override
    public <T extends Credential> T getCredential(Class<T> credentialType) {
        return null;
    }

    @Override
    public Set<Credential> getCredentials() {
        return Collections.emptySet();
    }

    @Override
    public <T> T getAttribute(String key) {
        return null;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return Collections.emptyMap();
    }

    @Override
    public Uni<Boolean> checkPermission(Permission permission) {
        return Uni.createFrom().item(false);
    }
}
