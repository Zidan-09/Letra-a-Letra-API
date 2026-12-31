package com.letraaletra.api.features.shop.infrastructure.cache;

import com.letraaletra.api.features.shop.application.port.ShopPurchasePort;
import com.letraaletra.api.features.shop.application.port.ShopPurchaseResult;
import com.letraaletra.api.features.user.infrastructure.cache.UserCacheKeys;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.Objects;
import java.util.UUID;

/**
 * Decorador de {@link ShopPurchasePort} (REDIS_CACHE_PLAN.md Fase 4).
 *
 * <p>A {@code sp_buy_offer} debita/credita a carteira diretamente no
 * Postgres, sem passar por {@code UserRepository.save}. Apos uma compra
 * bem-sucedida, evicta perfil + inventario do comprador after-commit; os
 * itens concedidos pelo caso de uso tambem passam pelo
 * {@code CachedInventoryRepository}.</p>
 */
public class CachedShopPurchasePort implements ShopPurchasePort {

    private final ShopPurchasePort delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedShopPurchasePort(ShopPurchasePort delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public ShopPurchaseResult purchase(UUID userId, UUID offerId) {
        ShopPurchaseResult result = delegate.purchase(userId, offerId);
        afterCommit.run(() -> {
            UserCacheKeys.evictInventoryAndProfile(cache, userId);
            cache.increment(SocialCacheKeys.transactionsVersionKey(userId));
        });
        return result;
    }
}
