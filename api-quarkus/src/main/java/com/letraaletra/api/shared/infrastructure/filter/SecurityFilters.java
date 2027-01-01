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

    /**
     * Segmentos literais de rotas irmãs capturados pelas rotas vert.x com
     * `:param` (ex.: {@code /ticket/my} casa {@code /ticket/:ticketId}).
     * Nunca são {@code UUID} e nunca disparam a guarda.
     */
    private static final java.util.Set<String> LITERAL_SEGMENTS = java.util.Set.of(
            "my", "public", "active", "username", "transactions", "pending", "sent",
            "request", "accept", "reject", "remove", "cancel", "code", "room-name",
            "untracked", "resource", "items", "wallet", "disable", "enable",
            "google", "refresh", "logout", "forgot-password", "verify-reset-code",
            "reset-password", "nickname", "me", "auth", "activate", "email", "guest", "link",
            "value", "resolve", "offers", "buy",
            // /admin/:adminId captura literais de 2 segmentos sob /admin
            "ticket", "audit", "logs",
            // GET /admin/info (rota literal de 1 segmento sob /admin)
            "info"
    );

    /** Templates JAX-RS cujos `@PathParam *Id` são `UUID` (espelho dos resources Quarkus). */
    private static final String[] UUID_PATH_TEMPLATES = {
            "/user/:userId/items",
            "/user/items/:itemId/consume",
            "/user/items/:itemId/equip",
            "/user/items/:itemId",
            "/user/:userId/ban",
            "/user/:userId/unban",
            "/user/:userId/grant-reward",
            "/user/:userId/wallet/revoke",
            "/admin/:adminId",
            "/admin/items/:itemId",
            "/admin/items/:itemId/enable",
            "/admin/items/:itemId/disable",
            "/admin/ticket/:ticketId/resolve",
            "/admin/audit/user/:userId",
            "/offer/:offerId",
            "/offer/enable/:offerId",
            "/offer/disable/:offerId",
            "/shop/offers/:offerId/buy",
            "/level/:levelId",
            "/ticket/:ticketId",
            "/transaction/:transactionId",
            "/transaction/user/:userId",
    };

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
        // Rotas Vert.x com params nomeados para popular `context.pathParams()`
        // nos templates UUID conhecidos, para que `hasInvalidUuidPathParam`
        // enxergue os valores antes do matching JAX-RS (que trata UUID
        // invalido como 404). `gameId` (logs) e `id` (auditoria) sao
        // String no Spring e ficam de fora — a guarda os ignora.
        for (String template : UUID_PATH_TEMPLATES) {
            router.route(template).order(-1).handler(context -> context.next());
        }
    }

    private void correlationAndAudit(RoutingContext context) {
        String requestId = UUID.randomUUID().toString();
        String sourceDetail = context.request().method().name() + " " + context.request().path();
        operationContext.bindRequest(requestId, sourceDetail);
        // Headers de seguranca do Spring Security (defaults de
        // `headers()`/`cacheControl`): cache-control/expires/pragma +
        // x-content-type-options/x-xss-protection; `vary` e emitido pelo
        // CORS do Quarkus quando ha Origin valida. Paridade Fase 9 (diff
        // semantico de headers, plano §9.3).
        context.response().headers()
                .add("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate")
                .add("Expires", "0")
                .add("Pragma", "no-cache")
                .add("X-Content-Type-Options", "nosniff")
                .add("X-XSS-Protection", "0")
                .add("Vary", "Origin, Access-Control-Request-Method, Access-Control-Request-Headers");

        context.addHeadersEndHandler(event -> {
            // O Spring emite Content-Type mesmo sem corpo (204 logout);
            // o 401 vazio do filtro nao o recebe (paridade Fase 9).
            if (context.response().getStatusCode() == 204
                    && !context.response().headers().contains("Content-Type")) {
                context.response().putHeader("Content-Type", "application/json");
            }
            // O writer do RESTEasy emite "application/json;charset=UTF-8";
            // o Spring nao inclui charset (paridade Fase 9).
            String ct = context.response().headers().get("Content-Type");
            if (ct != null && ct.startsWith("application/json;")) {
                context.response().putHeader("Content-Type", "application/json");
            }
            try {
                audit(context);
            } finally {
                operationContext.unbindRequest();
                JwtPrincipalIdentityAccessor.clear();
            }
        });
        context.next();
    }

    /**
     * Paridade de conversão de {@code @PathVariable UUID} do Spring
     * ({@code MethodArgumentTypeMismatchException} → 400
     * {@code INVALID_REQUEST}): o RESTEasy Reactive trata
     * {@code @PathParam UUID} inválido como rota não-casada (404), então
     * todo template {@code *Id} (valor não-UUID) é respondido aqui.
     *
     * <p>Roda no filtro de autenticação — <b>depois</b> do 401 anon do
     * Spring Security — porque no duplo snapshot da Fase 9 as rotas
     * protegidas respondem 401 sem token mesmo com UUID inválido no path;
     * só com token válido/inválido cai em 400/401 pela cadeia normal.
     * Os únicos {@code *Id} declarados {@code String}/{@code @PathVariable
     * String} no Spring são {@code gameId} (logs de jogo) e {@code id}
     * (auditoria de recurso), cujos valores não-UUID passam intactos.</p>
     */
    private boolean hasInvalidUuidPathParam(RoutingContext context) {
        for (Map.Entry<String, String> entry : context.pathParams().entrySet()) {
            String name = entry.getKey();
            if (!name.endsWith("Id") || "gameId".equals(name)) {
                continue;
            }
            String value = entry.getValue();
            // A rota vert.x captura segmentos literais de rotas irmas
            // (ex.: GET /ticket/my casa /ticket/:ticketId com
            // ticketId="my"); literais conhecidos nunca sao UUID.
            if (LITERAL_SEGMENTS.contains(value)) {
                continue;
            }
            if (!isUuid(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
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

        // Ordem do Spring: seguranca (401) -> media type (415) ->
        // conversao de path param (400). Rotas multipart com
        // Content-Type nao-multipart devem cair no 415 do JAX-RS,
        // nao na guarda UUID (paridade Fase 9, PUT /admin/items).
        String contentType = context.request().getHeader("Content-Type");
        // So PUT /admin/items/{itemId} (e POST /admin/items) sao multipart:
        // GET/DELETE/PATCH do mesmo prefixo mantem a guarda UUID (Spring 400).
        boolean multipartMismatch = "PUT".equals(method) && path.startsWith("/admin/items")
                && (contentType == null || !contentType.toLowerCase().contains("multipart/form-data"));
        if (!multipartMismatch && hasInvalidUuidPathParam(context)) {
            context.response()
                    .setStatusCode(400)
                    .putHeader("Content-Type", "application/json")
                    .end("{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Requisição inválida.\"}");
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
                if (principal != null && !multipartMismatch && hasInvalidUuidPathParam(context)) {
                    context.response()
                            .setStatusCode(400)
                            .putHeader("Content-Type", "application/json")
                            .end("{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Requisição inválida.\"}");
                    return;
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
