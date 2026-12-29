package com.letraaletra.api.shared.infrastructure.config;

import com.letraaletra.api.shared.domain.AuthenticatedUser;

/** Principal resolvido pelo mecanismo, legivel pelos filtros da mesma requisicao. */
public final class JwtPrincipalIdentityAccessor {

    private static final ThreadLocal<AuthenticatedUser> CURRENT = new ThreadLocal<>();

    private JwtPrincipalIdentityAccessor() {
    }

    public static void set(AuthenticatedUser user) {
        CURRENT.set(user);
    }

    public static AuthenticatedUser current() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
