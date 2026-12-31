package com.letraaletra.api.shared.infrastructure.filter;

import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Port do {@code RateLimitFilter} Spring: janela fixa 30 req/60s por
 * {@code remoteAddr:URI} nos caminhos protegidos, 429 com o mesmo corpo
 * JSON e header {@code Retry-After}.
 */
@ApplicationScoped
public class RateLimitFilter {

    @ConfigProperty(name = "app.rate-limit.enabled", defaultValue = "true")
    boolean enabled;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private static final class Window {
        final AtomicInteger count = new AtomicInteger(0);
        final AtomicLong windowStart = new AtomicLong(System.currentTimeMillis());
    }

    private static final int MAX_REQUESTS_PER_MINUTE = 30;
    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_TRACKED_WINDOWS = 2_000;

    public void filter(RoutingContext context) {
        String path = context.request().path();
        String method = context.request().method().name();
        if (!enabled || !isProtected(path, method)) {
            context.next();
            return;
        }

        String remoteAddr = context.request().remoteAddress() != null
                ? context.request().remoteAddress().host() : "unknown";
        String key = remoteAddr + ":" + path;
        Window w = windows.computeIfAbsent(key, k -> new Window());
        long now = System.currentTimeMillis();
        long start = w.windowStart.get();
        if (now - start > WINDOW_MS) {
            synchronized (w) {
                if (now - w.windowStart.get() > WINDOW_MS) {
                    w.windowStart.set(now);
                    w.count.set(0);
                }
            }
            start = w.windowStart.get();
        }
        int current = w.count.incrementAndGet();
        evictExpiredWindows(now);
        if (current > MAX_REQUESTS_PER_MINUTE) {
            long retryAfterSeconds = Math.max(1L, (WINDOW_MS - (now - start) + 999L) / 1000L);
            context.response()
                    .putHeader("Retry-After", String.valueOf(retryAfterSeconds))
                    .setStatusCode(429)
                    .putHeader("Content-Type", "application/json")
                    .end("{\"success\":false,\"code\":\"RATE_LIMIT_EXCEEDED\",\"message\":\"Muitas requisições. Tente novamente em instantes.\"}");
            return;
        }
        context.next();
    }

    private boolean isProtected(String path, String method) {
        if ("POST".equalsIgnoreCase(method)) {
            if (isPasswordResetPath(path)) return true;
            if (path.equals("/user")) return true;
            if (path.startsWith("/user/auth")) return true;
            if (path.startsWith("/user/link/")) return true;
            if (path.startsWith("/admin/auth")) return true;
            if (path.equals("/ticket")) return true;
            if (path.equals("/friend/request")) return true;
            if (path.startsWith("/shop/offers/")) return true;
        }
        if ("PATCH".equalsIgnoreCase(method) && isFriendMutationPath(path)) return true;
        return isMutating(method)
                && (path.equals("/admin") || path.startsWith("/admin/"));
    }

    private boolean isFriendMutationPath(String path) {
        return path.equals("/friend/accept")
                || path.equals("/friend/reject")
                || path.equals("/friend/remove")
                || path.equals("/friend/cancel");
    }

    private boolean isPasswordResetPath(String path) {
        return path.equals("/user/auth/forgot-password")
                || path.equals("/user/auth/verify-reset-code")
                || path.equals("/user/auth/reset-password")
                || path.equals("/admin/auth/forgot-password")
                || path.equals("/admin/auth/verify-reset-token")
                || path.equals("/admin/auth/reset-password");
    }

    private boolean isMutating(String method) {
        return "POST".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);
    }

    private void evictExpiredWindows(long now) {
        if (windows.size() <= MAX_TRACKED_WINDOWS) return;
        long cutoff = now - WINDOW_MS;
        windows.entrySet().removeIf(entry -> entry.getValue().windowStart.get() < cutoff);
    }
}
