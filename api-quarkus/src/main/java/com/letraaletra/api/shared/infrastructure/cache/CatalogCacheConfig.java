package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.items.infrastructure.cache.CachedItemRepository;
import com.letraaletra.api.features.items.infrastructure.persistence.postgres.adapter.JpaItemRepository;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.features.levels.infrastructure.cache.CachedLevelRepository;
import com.letraaletra.api.features.levels.infrastructure.persistence.postgres.adapter.JpaLevelRepository;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.features.offers.infrastructure.cache.CachedOfferRepository;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.adapter.JpaOfferRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Wiring CDI dos decoradores de catalogo (REDIS_CACHE_PLAN.md Fase 2).
 *
 * <p>Os produtores sao {@code @Alternative} com prioridade: eles vencem
 * os beans {@code Jpa*} {@code @ApplicationScoped} na resolucao do tipo
 * de dominio, entao todos os chamadores enxergam o decorador sem mudanca
 * nenhuma. Os {@code Jpa*} continuam acessiveis pelo tipo concreto como
 * delegate cru.</p>
 */
@ApplicationScoped
public class CatalogCacheConfig {

    @Inject
    CachePort cache;

    @Inject
    AfterCommitRunner afterCommit;

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public ItemRepository itemRepository(JpaItemRepository delegate) {
        return new CachedItemRepository(delegate, cache, afterCommit);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public OfferRepository offerRepository(JpaOfferRepository delegate) {
        return new CachedOfferRepository(delegate, cache, afterCommit);
    }

    @Produces
    @ApplicationScoped
    @Alternative
    @Priority(10)
    public LevelRepository levelRepository(JpaLevelRepository delegate) {
        return new CachedLevelRepository(delegate, cache, afterCommit);
    }
}
