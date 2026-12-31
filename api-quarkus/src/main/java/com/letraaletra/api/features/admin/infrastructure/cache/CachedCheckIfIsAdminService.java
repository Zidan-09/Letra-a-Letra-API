package com.letraaletra.api.features.admin.infrastructure.cache;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.exception.AdminNotFoundException;
import com.letraaletra.api.features.admin.domain.exception.PermissionDeniedException;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.shared.domain.security.exceptions.UserIsNotAdminException;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Decorador cache-aside do {@link AdminChecker} (REDIS_CACHE_PLAN.md §6.6/Fase 3).
 *
 * <p>Le as permissoes do snapshot de principal (mesma chave do resolver):
 * permissao revogada e negada assim que o snapshot e evictado na escrita
 * ({@code UpdateAdmin}/{@code DeleteAdmin}/reset). Miss delega para o
 * checker cru e grava o snapshot. A checagem precede qualquer hit de
 * rota — rotas admin seguem nao cacheadas (§11.2). Fail-open.</p>
 */
public class CachedCheckIfIsAdminService implements AdminChecker {

    static final Duration PRINCIPAL_TTL = Duration.ofSeconds(30);

    private final AdminChecker delegate;
    private final AdminRepository adminRepository;
    private final CachePort cache;

    public CachedCheckIfIsAdminService(
            AdminChecker delegate,
            AdminRepository adminRepository,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.adminRepository = Objects.requireNonNull(adminRepository);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public void check(AuthenticatedUser principal, PermissionKey key, PermissionAction action) {
        if (principal == null || !principal.isAdmin()) {
            throw new UserIsNotAdminException();
        }
        if (principal.auth() == null) {
            delegate.check(principal, key, action);
            return;
        }

        String cacheKey = PrincipalCacheKeys.adminKey(principal.auth());
        Optional<AdminPrincipalSnapshot> hit = readSnapshot(cacheKey);
        if (hit.isPresent()) {
            if (!hit.get().can(key, action)) {
                throw new PermissionDeniedException();
            }
            return;
        }

        delegate.check(principal, key, action);
        Admin admin = adminRepository.find(principal.auth()).orElseThrow(AdminNotFoundException::new);
        Map<PermissionKey, Set<PermissionAction>> permissions = new EnumMap<>(PermissionKey.class);
        if (admin.getPermissions() != null) {
            for (Permission permission : admin.getPermissions().getAll()) {
                permissions.put(permission.key(), Set.copyOf(permission.actions()));
            }
        }
        AdminPrincipalSnapshot snapshot = AdminPrincipalSnapshot.of(
                admin.getId(), admin.getName(), admin.getTokenVersion(), admin.isSuper(), permissions);
        cache.set(cacheKey, CacheJson.write(snapshot), PRINCIPAL_TTL);
    }

    private Optional<AdminPrincipalSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, AdminPrincipalSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
