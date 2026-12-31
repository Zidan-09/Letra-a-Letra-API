package com.letraaletra.api.features.admin.infrastructure.cache;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.AdminsPage;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador somente-escrita de {@link AdminRepository} (REDIS_CACHE_PLAN.md Fase 3).
 *
 * <p>Leituras delegam sem cachear (o cache vive nos resolvers/checker, que
 * validam {@code tokenVersion} em todo hit). {@code save}/{@code delete}
 * evictam o snapshot de principal after-commit — ponto unico que cobre
 * rotacao de versao, permissoes, {@code isSuper}, ativacao e reset.</p>
 */
public class CachedAdminRepository implements AdminRepository {

    private final AdminRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedAdminRepository(AdminRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public void save(Admin admin) {
        delegate.save(admin);
        if (admin != null) {
            UUID adminId = admin.getId();
            afterCommit.run(() -> cache.evict(PrincipalCacheKeys.adminKey(adminId)));
        }
    }

    @Override
    public void delete(Admin admin) {
        delegate.delete(admin);
        if (admin != null) {
            UUID adminId = admin.getId();
            afterCommit.run(() -> cache.evict(PrincipalCacheKeys.adminKey(adminId)));
        }
    }

    @Override
    public Optional<Admin> find(UUID adminId) {
        return delegate.find(adminId);
    }

    @Override
    public Optional<Admin> findByEmail(String email) {
        return delegate.findByEmail(email);
    }

    @Override
    public boolean existsByEmail(String email) {
        return delegate.existsByEmail(email);
    }

    @Override
    public PageResult<Admin> getAdmins(AdminsPage page) {
        return delegate.getAdmins(page);
    }

    @Override
    public long count() {
        return delegate.count();
    }
}
