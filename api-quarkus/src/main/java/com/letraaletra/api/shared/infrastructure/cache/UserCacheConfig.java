package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.inventory.infrastructure.cache.CachedInventoryRepository;
import com.letraaletra.api.features.inventory.infrastructure.persistence.postgres.adapter.JpaInventoryRepository;
import com.letraaletra.api.features.shop.application.port.ShopPurchasePort;
import com.letraaletra.api.features.shop.infrastructure.cache.CachedShopPurchasePort;
import com.letraaletra.api.features.shop.infrastructure.persistence.ShopPurchaseAdapter;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.user.infrastructure.cache.CachedUserRepository;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Wiring CDI dos ganchos de escrita por usuario (REDIS_CACHE_PLAN.md Fase 4).
 *
 * <p>Produtores {@code @Alternative} sobre os beans {@code Jpa*}/{@code ShopPurchaseAdapter}
 * concretos, mesmo padrao da Fase 2: os chamadores enxergam o decorador sem mudanca.
 * Os decoradores sao somente-escrita (leituras delegam), entao o resolver de
 * principal e as rotas de outro usuario nao sao afetados.</p>
 */
@ApplicationScoped
public class UserCacheConfig {

    @Inject
    CachePort cache;

    @Inject
    AfterCommitRunner afterCommit;

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public UserRepository userRepository(JpaUserRepository delegate) {
        return new CachedUserRepository(delegate, cache, afterCommit);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public InventoryRepository inventoryRepository(JpaInventoryRepository delegate) {
        return new CachedInventoryRepository(delegate, cache, afterCommit);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public ShopPurchasePort shopPurchasePort(ShopPurchaseAdapter delegate) {
        return new CachedShopPurchasePort(delegate, cache, afterCommit);
    }
}
