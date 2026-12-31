package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.admin.infrastructure.cache.CachedAdminPrincipalResolver;
import com.letraaletra.api.features.admin.infrastructure.cache.CachedAdminRepository;
import com.letraaletra.api.features.admin.infrastructure.cache.CachedCheckIfIsAdminService;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.adapter.JpaAdminRepository;
import com.letraaletra.api.features.admin.infrastructure.service.AdminPrincipalResolver;
import com.letraaletra.api.features.admin.infrastructure.service.CheckIfIsAdminService;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.user.infrastructure.cache.CachedUserPrincipalResolver;
import com.letraaletra.api.features.user.infrastructure.service.UserPrincipalResolver;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;

/**
 * Wiring CDI do snapshot de principal (REDIS_CACHE_PLAN.md Fase 3).
 *
 * <p>Produtores {@code @Alternative} com prioridade sobre os beans crus:
 * resolvers e checker passam a ser cache-aside; o repositorio de admin
 * ganha eviccao after-commit. O resolver de usuario e injetado aqui pelo
 * tipo concreto {@code UserPrincipalResolver} (delegate cru), evitando
 * ciclo com o produtor {@code @Alternative} de {@link RolePrincipalResolver}.</p>
 */
@ApplicationScoped
public class PrincipalCacheConfig {

    @Inject
    CachePort cache;

    @Inject
    AfterCommitRunner afterCommit;

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    @Typed(RolePrincipalResolver.class)
    public RolePrincipalResolver userPrincipalResolver(
            UserPrincipalResolver delegate,
            UserRepository userRepository
    ) {
        return new CachedUserPrincipalResolver(delegate, userRepository, cache);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    @Typed(RolePrincipalResolver.class)
    public RolePrincipalResolver adminPrincipalResolver(
            AdminPrincipalResolver delegate,
            AdminRepository adminRepository
    ) {
        return new CachedAdminPrincipalResolver(delegate, adminRepository, cache);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public AdminRepository adminRepository(JpaAdminRepository delegate) {
        return new CachedAdminRepository(delegate, cache, afterCommit);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public AdminChecker adminChecker(
            CheckIfIsAdminService delegate,
            AdminRepository adminRepository
    ) {
        return new CachedCheckIfIsAdminService(delegate, adminRepository, cache);
    }
}
