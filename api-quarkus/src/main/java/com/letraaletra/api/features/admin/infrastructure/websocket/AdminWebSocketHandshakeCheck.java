package com.letraaletra.api.features.admin.infrastructure.websocket;

import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.websockets.next.HttpUpgradeCheck;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Port Quarkus (Fase 8) do {@code AuthHandshakeAdminInterceptor} Spring:
 * token {@code ?token=} ausente/invalido ou role != ADMIN -> 401 no
 * handshake ({@code rejectUpgrade(401)}; achado Fase 6). A origem e
 * validada contra {@code app.cors.allowed-origins} (paridade com o
 * {@code AdminWebSocketConfig}: {@code *} ou lista separada por virgula);
 * sem header {@code Origin} (cliente nao-browser) o upgrade segue.
 * O endpoint relê o token no {@code @OnOpen} para gravar o adminId.
 */
@ApplicationScoped
public class AdminWebSocketHandshakeCheck implements HttpUpgradeCheck {

    @Inject
    TokenService tokenService;

    @ConfigProperty(name = "app.cors.allowed-origins", defaultValue = "*")
    String allowedOrigins;

    @Override
    public boolean appliesTo(String endpointId) {
        return AdminWebSocketEndpoint.ENDPOINT_ID.equals(endpointId);
    }

    @Override
    public Uni<CheckResult> perform(HttpUpgradeContext context) {
        var request = context.httpRequest();

        String origin = request.getHeader("Origin");
        if (origin != null && !originAllowed(origin)) {
            return CheckResult.rejectUpgrade(403);
        }

        String token = extractToken(request.uri());

        try {
            TokenContent content = tokenService.getTokenContent(token);
            if (content == null || !Roles.ADMIN.equals(content.role())) {
                return CheckResult.rejectUpgrade(401);
            }
        } catch (Exception e) {
            return CheckResult.rejectUpgrade(401);
        }

        return CheckResult.permitUpgrade();
    }

    private boolean originAllowed(String origin) {
        String configured = allowedOrigins == null ? "*" : allowedOrigins.trim();
        if ("*".equals(configured)) {
            return true;
        }
        List<String> allowed = Arrays.stream(configured.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return allowed.contains(origin) || allowed.contains("*");
    }

    /**
     * Token de {@code ?token=} a partir da URI/query do upgrade
     * (o {@code HttpServerRequest} do Vert.x expoe {@code query()}).
     */
    static String extractToken(String uri) {
        if (uri == null) {
            return null;
        }
        int q = uri.indexOf('?');
        if (q < 0 || q == uri.length() - 1) {
            return null;
        }
        for (String part : uri.substring(q + 1).split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && "token".equals(kv[0])) {
                return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
