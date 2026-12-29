package com.letraaletra.api.shared.infrastructure.config;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import io.vertx.ext.web.RoutingContext;

/**
 * Principal resolvido pelo mecanismo/filtro, legivel na mesma requisicao.
 *
 * <p>O ThreadLocal so serve ao filtro de auditoria (event-loop, mesma
 * thread). Os resources {@code @Blocking} rodam em worker threads, onde o
 * ThreadLocal do event-loop nao alcanca — para eles o principal viaja no
 * {@link RoutingContext} (gravado pelo SecurityFilters via
 * {@link #set(RoutingContext, AuthenticatedUser)}) e e lido por
 * {@link #current(RoutingContext)}.
 */
public final class JwtPrincipalIdentityAccessor {

    /** Chave do principal no RoutingContext da requisicao. */
    public static final String ROUTING_CONTEXT_KEY = "authenticatedUser";

    private static final ThreadLocal<AuthenticatedUser> CURRENT = new ThreadLocal<>();

    private JwtPrincipalIdentityAccessor() {
    }

    public static void set(AuthenticatedUser user) {
        CURRENT.set(user);
    }

    /** Grava o principal no RoutingContext (visivel tambem em worker threads). */
    public static void set(RoutingContext context, AuthenticatedUser user) {
        if (context != null && user != null) {
            context.put(ROUTING_CONTEXT_KEY, user);
        }
    }

    public static AuthenticatedUser current() {
        return CURRENT.get();
    }

    /** Principal da requisicao a partir do RoutingContext (fallback: ThreadLocal). */
    public static AuthenticatedUser current(RoutingContext context) {
        if (context == null) {
            return CURRENT.get();
        }
        AuthenticatedUser fromContext = context.get(ROUTING_CONTEXT_KEY);
        return fromContext != null ? fromContext : CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
