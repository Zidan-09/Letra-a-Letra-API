package com.letraaletra.api.shared.infrastructure.config;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.quarkus.vertx.http.runtime.security.HttpCredentialTransport;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;
import io.quarkus.arc.Unremovable;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * Port do {@code JwtAuthenticationFilter} Spring: Bearer -> jjwt ->
 * {@link RolePrincipalResolver} pelo role -> principal {@link AuthenticatedUser}.
 * Toda falha e engolida (retorna identidade anonima), como no filtro Spring:
 * quem decide 401 e a politica de autorizacao, nao o mecanismo.
 */
@Unremovable
@ApplicationScoped
public class JwtAuthenticationMechanism implements HttpAuthenticationMechanism {

    @Inject
    TokenService tokenService;

    @Inject
    Instance<RolePrincipalResolver> resolvers;

    @Inject
    ExecutorService executorService;

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context, IdentityProviderManager identityProviderManager) {
        String authorization = context.request().getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return Uni.createFrom().nullItem();
        }
        String token = authorization.substring(7);
        return Uni.createFrom().item(() -> resolveIdentity(token))
                .runSubscriptionOn(executorService);
    }

    private SecurityIdentity resolveIdentity(String token) {
        try {
            TokenContent content = tokenService.getTokenContent(token);
            RolePrincipalResolver resolver = resolversByRole().get(content.role());
            if (resolver == null) {
                throw new InvalidTokenException();
            }
            AuthenticatedUser principal = resolver.resolve(content);
            JwtPrincipalIdentityAccessor.set(principal);
            return new JwtPrincipalIdentity(principal);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Map<Roles, RolePrincipalResolver> resolversByRole() {
        Map<Roles, RolePrincipalResolver> map = new HashMap<>();
        for (RolePrincipalResolver resolver : resolvers) {
            map.put(resolver.role(), resolver);
        }
        return map;
    }

    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        return Uni.createFrom().item(new ChallengeData(401, null, null));
    }

    @Override
    public Uni<HttpCredentialTransport> getCredentialTransport(RoutingContext context) {
        HttpCredentialTransport transport = new HttpCredentialTransport(
                HttpCredentialTransport.Type.AUTHORIZATION, "Bearer");
        return Uni.createFrom().item(transport);
    }

    @Override
    public int getPriority() {
        return 1000;
    }
}
