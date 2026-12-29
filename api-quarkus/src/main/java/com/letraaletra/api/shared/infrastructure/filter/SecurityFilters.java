package com.letraaletra.api.shared.infrastructure.filter;

import com.letraaletra.api.shared.application.port.AuditService;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import com.letraaletra.api.shared.infrastructure.audit.MdcOperationContext;
import com.letraaletra.api.shared.infrastructure.config.JwtHttpSecurityPolicy;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import io.quarkus.runtime.StartupEvent;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ManagedContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.slf4j.event.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * Filtros HTTP da Fase 5 portados do Spring:
 * <ul>
 *   <li>correlação de requisição (MDC) — {@code RequestCorrelationFilter};</li>
 *   <li>autenticação Bearer + autorização permitAll/authenticated —
 *       {@code JwtAuthenticationFilter} + {@code authorizeHttpRequests}.
 *       A autenticação roda aqui (síncrona no executor) em vez de depender
 *       exclusiva do {@code HttpAuthenticationMechanism} proativo, cujo
 *       registro por {@code quarkus.http.auth.permission} não disparou
 *       neste setup 3.20.3; o mecanismo continua registrado para
 *       populações de identidade via {@code @Authenticated};</li>
 *   <li>auditoria pós-resposta — {@code AuditInterceptor};</li>
 *   <li>rate-limit — {@code RateLimitFilter}.</li>
 * </ul>
 * Ordem: correlação (0) → autenticação/autorização (1) → rate-limit (2).
 * 401/403 com corpo vazio ({@code sendError} Spring).
 */
@ApplicationScoped
public class SecurityFilters {

    @Inject
    MdcOperationContext operationContext;

    @Inject
    AuditService auditService;

    @Inject
    RateLimitFilter rateLimitFilter;

    @Inject
    TokenService tokenService;

    @Inject
    Instance<RolePrincipalResolver> resolvers;

    @Inject
    ExecutorService executorService;

    void onStart(@Observes StartupEvent event, Router router) {
        router.route().order(0).handler(this::correlationAndAudit);
        router.route().order(1).handler(this::authenticateAndAuthorize);
        router.route().order(2).handler(rateLimitFilter::filter);
    }

    private void correlationAndAudit(RoutingContext context) {
        String requestId = UUID.randomUUID().toString();
        String sourceDetail = context.request().method().name() + " " + context.request().path();
        operationContext.bindRequest(requestId, sourceDetail);
        context.addHeadersEndHandler(event -> {
            try {
                audit(context);
            } finally {
                operationContext.unbindRequest();
                JwtPrincipalIdentityAccessor.clear();
            }
        });
        context.next();
    }

    private void authenticateAndAuthorize(RoutingContext context) {
        String authorization = context.request().getHeader("Authorization");
        String path = context.request().path();
        String method = context.request().method().name();

        boolean permitAll = JwtHttpSecurityPolicy.isPermitAll(path, method);
        boolean needsAuth = authorization != null && authorization.startsWith("Bearer ");

        if (!needsAuth) {
            if (permitAll) {
                context.next();
            } else {
                // sendError(401) Spring: corpo vazio, sem JSON de erro.
                context.response().setStatusCode(401).end();
            }
            return;
        }

        // Resolver acessa EntityManager (blocking): despacha para worker
        // com o request context CDI propagado (Arc).
        executorService.execute(() -> {
            ManagedContext requestContext = Arc.container().requestContext();
            boolean activated = false;
            if (!requestContext.isActive()) {
                requestContext.activate();
                activated = true;
            }
            AuthenticatedUser principal;
            try {
                principal = resolvePrincipal(authorization);
            } finally {
                if (activated) {
                    requestContext.deactivate();
                }
            }
            context.vertx().runOnContext(event -> {
                if (principal != null) {
                    JwtPrincipalIdentityAccessor.set(principal);
                    JwtPrincipalIdentityAccessor.set(context, principal);
                }
                if (permitAll || principal != null) {
                    context.next();
                } else {
                    context.response().setStatusCode(401).end();
                }
            });
        });
    }

    private AuthenticatedUser resolvePrincipal(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        String token = authorization.substring(7);
        try {
            TokenContent content = tokenService.getTokenContent(token);
            RolePrincipalResolver resolver = resolversByRole().get(content.role());
            if (resolver == null) {
                throw new InvalidTokenException();
            }
            return resolver.resolve(content);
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

    private void audit(RoutingContext context) {
        int status = context.response().getStatusCode();
        // headers-end pode disparar antes de o worker de autenticacao gravar
        // o ThreadLocal (event-loop); o principal viaja no RoutingContext.
        AuthenticatedUser user = JwtPrincipalIdentityAccessor.current(context);
        String username = user == null ? "anonymous" : user.name();
        String userId = user == null ? "" : user.auth().toString();
        String action = deriveAction(context.request().path());
        String resourceId = deriveResourceId(context);

        Throwable failure = context.failure();
        String exMessage = "";
        if (failure != null) {
            Throwable result = failure;
            while (result.getCause() != null) {
                result = result.getCause();
            }
            exMessage = " = Exception: %s".formatted(result.getMessage());
        }

        Level level = status >= 500 ? Level.ERROR : status >= 400 ? Level.WARN : Level.INFO;
        String message = "{} ({}) {} {} ({})" + exMessage;
        if (user != null && user.isAdmin()) {
            auditService.admin(level, message, username, userId, action, resourceId, status);
        } else {
            auditService.game(level, message, username, userId, action, resourceId, status);
        }
    }

    private String deriveAction(String path) {
        String trimmed = path == null ? "" : path.replaceFirst("^/", "");
        int slash = trimmed.indexOf('/');
        String first = slash >= 0 ? trimmed.substring(0, slash) : trimmed;
        return first.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase();
    }

    private String deriveResourceId(RoutingContext context) {
        StringBuilder sb = new StringBuilder();
        context.pathParams().values().forEach(v -> {
            if (sb.length() > 0) sb.append(' ');
            sb.append(v);
        });
        return sb.toString();
    }
}
