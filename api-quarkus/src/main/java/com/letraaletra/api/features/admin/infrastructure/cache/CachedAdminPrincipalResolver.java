package com.letraaletra.api.features.admin.infrastructure.cache;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.exception.AdminNotFoundException;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.exception.SessionExpiredException;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Decorador cache-aside do resolver de principal de admin
 * (REDIS_CACHE_PLAN.md §6.6/Fase 3).
 *
 * <p>Hit valida {@code tokenVersion} do snapshot contra o token e devolve
 * o principal com {@code isSuper} do snapshot. Miss delega ao resolver
 * cru e grava snapshot minimo (sem {@code passwordHash}/e-mail). TTL 30 s
 * + jitter no adapter; eviccao after-commit em {@code save}/{@code delete}
 * do agregado (ver {@code CachedAdminRepository}). Fail-open.</p>
 */
public class CachedAdminPrincipalResolver implements RolePrincipalResolver {

    static final Duration PRINCIPAL_TTL = Duration.ofSeconds(30);

    private final RolePrincipalResolver delegate;
    private final AdminRepository adminRepository;
    private final CachePort cache;

    public CachedAdminPrincipalResolver(
            RolePrincipalResolver delegate,
            AdminRepository adminRepository,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.adminRepository = Objects.requireNonNull(adminRepository);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public Roles role() {
        return delegate.role();
    }

    @Override
    public AuthenticatedUser resolve(TokenContent content) {
        if (content == null || content.id() == null || content.tokenVersion() == null) {
            return delegate.resolve(content);
        }
        String key = PrincipalCacheKeys.adminKey(content.id());
        Optional<AdminPrincipalSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            AdminPrincipalSnapshot snapshot = hit.get();
            if (!Objects.equals(snapshot.tokenVersion(), content.tokenVersion())) {
                throw new SessionExpiredException();
            }
            return snapshot.toPrincipal();
        }

        AuthenticatedUser resolved = delegate.resolve(content);
        Admin admin = adminRepository.find(content.id()).orElseThrow(AdminNotFoundException::new);
        Map<com.letraaletra.api.shared.domain.security.PermissionKey, Set<com.letraaletra.api.shared.domain.security.PermissionAction>> permissions =
                new EnumMap<>(com.letraaletra.api.shared.domain.security.PermissionKey.class);
        if (admin.getPermissions() != null) {
            for (Permission permission : admin.getPermissions().getAll()) {
                permissions.put(permission.key(), Set.copyOf(permission.actions()));
            }
        }
        AdminPrincipalSnapshot snapshot = AdminPrincipalSnapshot.of(
                admin.getId(), admin.getName(), admin.getTokenVersion(), admin.isSuper(), permissions);
        cache.set(key, CacheJson.write(snapshot), PRINCIPAL_TTL);
        return resolved;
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
