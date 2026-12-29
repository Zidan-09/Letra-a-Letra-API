package com.letraaletra.api.shared.infrastructure.config;

import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.security.HttpSecurityPolicy;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Politica HTTP da Fase 5 (port do {@code authorizeHttpRequests} do
 * SecurityConfig Spring): lista permitAll exata; demais paths exigem
 * identidade autenticada. Nomeada {@code jwt-policy} para referencia
 * explicita na configuracao de permissao.
 */
@ApplicationScoped
public class JwtHttpSecurityPolicy implements HttpSecurityPolicy {

    @Override
    public String name() {
        return "jwt-policy";
    }

    @Override
    public Uni<CheckResult> checkPermission(RoutingContext context,
                                            Uni<SecurityIdentity> identityUni,
                                            AuthorizationRequestContext requestContext) {
        String path = context.request().path();
        String method = context.request().method().name();
        if (isPermitAll(path, method)) {
            return identityUni.onItem().transform(id ->
                    new CheckResult(true, id));
        }
        return identityUni.onItem().transform(id ->
                new CheckResult(id != null && !id.isAnonymous(), id));
    }

    public static boolean isPermitAll(String path, String method) {
        // POST /user (registro) — SecurityConfig: requestMatchers(HttpMethod.POST, "/user")
        if ("POST".equalsIgnoreCase(method) && path.equals("/user")) {
            return true;
        }
        if (path.startsWith("/user/auth/") || path.equals("/user/auth")) return true;
        if (path.startsWith("/admin/auth/") || path.equals("/admin/auth")) return true;
        if (path.startsWith("/ws/") || path.equals("/ws")) return true;
        if (path.equals("/actuator/health")) return true;
        if (path.equals("/admin/activate")) return true;
        // probes de teste (Fase 5) — removidos quando os endpoints reais chegarem
        if (path.equals("/__security-probe/public")) return true;
        if (path.equals("/__error-probe") || path.startsWith("/__error-probe/")) return true;
        if (path.equals("/__security-probe")) return true;
        return false;
    }
}
