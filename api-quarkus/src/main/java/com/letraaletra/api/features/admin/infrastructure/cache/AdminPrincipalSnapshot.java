package com.letraaletra.api.features.admin.infrastructure.cache;

import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Snapshot minimo de seguranca do principal de admin
 * (REDIS_CACHE_PLAN.md §6.6/Fase 3).
 *
 * <p>Replica {@code tokenVersion}, {@code isSuper} e as permissoes
 * (chave × acoes). Nunca inclui {@code passwordHash} nem e-mail de
 * recuperacao. O {@code AdminChecker} le permissoes daqui: permissao
 * revogada so volta com a proxima resolucao apos a eviccao (§11.2).</p>
 */
public record AdminPrincipalSnapshot(
        UUID adminId,
        String name,
        UUID tokenVersion,
        boolean isSuper,
        Map<PermissionKey, List<PermissionAction>> permissions
) {

    public static AdminPrincipalSnapshot of(
            UUID adminId,
            String name,
            UUID tokenVersion,
            boolean isSuper,
            Map<PermissionKey, Set<PermissionAction>> permissions
    ) {
        Map<PermissionKey, List<PermissionAction>> copy = new EnumMap<>(PermissionKey.class);
        if (permissions != null) {
            permissions.forEach((key, actions) ->
                    copy.put(key, actions == null ? List.of() : List.copyOf(actions)));
        }
        return new AdminPrincipalSnapshot(adminId, name, tokenVersion, isSuper,
                Collections.unmodifiableMap(copy));
    }

    public boolean can(PermissionKey key, PermissionAction action) {
        if (key == null || action == null || permissions == null) {
            return false;
        }
        List<PermissionAction> actions = permissions.get(key);
        return actions != null && actions.contains(action);
    }

    public Map<PermissionKey, Set<PermissionAction>> permissionsAsSets() {
        Map<PermissionKey, Set<PermissionAction>> result = new EnumMap<>(PermissionKey.class);
        if (permissions != null) {
            permissions.forEach((key, actions) -> result.put(key, Set.copyOf(actions)));
        }
        return result;
    }

    public List<Permission> permissionsList() {
        if (permissions == null) {
            return List.of();
        }
        return permissions.entrySet().stream()
                .map(entry -> new Permission(entry.getKey(), Set.copyOf(entry.getValue())))
                .toList();
    }

    public AuthenticatedUser toPrincipal() {
        return new AuthenticatedUser(adminId, name, true, isSuper);
    }
}
