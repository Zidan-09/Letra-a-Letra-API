package com.letraaletra.api.features.offers.infrastructure.cache;

import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador cache-aside de {@link OfferRepository} (REDIS_CACHE_PLAN.md
 * Fase 2): {@code shop:active-offers} e {@code offers:id} com TTL 60 s.
 *
 * <p>Listagens paginadas ({@code get}) NAO sao cacheadas: variam muito e
 * sao uso admin. A compra revalida a oferta no Postgres
 * ({@code sp_buy_offer}), entao o stale de ate 60 s da listagem e cosmetico.</p>
 */
public class CachedOfferRepository implements OfferRepository {

    static final Duration OFFER_TTL = Duration.ofSeconds(60);
    static final String ACTIVE_KEY = "shop:active-offers";

    private final OfferRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedOfferRepository(OfferRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public List<Offer> getActiveOffers() {
        Optional<List<OfferSnapshot>> hit = readList(ACTIVE_KEY);
        if (hit.isPresent()) {
            return hit.get().stream().map(OfferSnapshot::toDomain).toList();
        }
        List<Offer> loaded = delegate.getActiveOffers();
        cache.set(ACTIVE_KEY,
                CacheJson.write(loaded.stream().map(OfferSnapshot::fromDomain).toList()),
                OFFER_TTL);
        return loaded;
    }

    @Override
    public Optional<Offer> findById(UUID offerId) {
        if (offerId == null) {
            return delegate.findById(offerId);
        }
        String key = offerKey(offerId);
        Optional<OfferSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return Optional.of(hit.get().toDomain());
        }
        Optional<Offer> loaded = delegate.findById(offerId);
        loaded.ifPresent(offer -> cache.set(key, CacheJson.write(OfferSnapshot.fromDomain(offer)), OFFER_TTL));
        return loaded;
    }

    @Override
    public PageResult<Offer> get(OffersPage page) {
        return delegate.get(page);
    }

    @Override
    public void save(Offer offer) {
        delegate.save(offer);
        UUID offerId = offer.getOfferId();
        afterCommit.run(() -> cache.evict(ACTIVE_KEY, offerKey(offerId)));
    }

    @Override
    public void delete(Offer offer) {
        delegate.delete(offer);
        UUID offerId = offer.getOfferId();
        afterCommit.run(() -> cache.evict(ACTIVE_KEY, offerKey(offerId)));
    }

    @Override
    public void expireOffers() {
        delegate.expireOffers();
        afterCommit.run(() -> cache.evict(ACTIVE_KEY));
    }

    @Override
    public List<UUID> findActiveExpiredIds() {
        return delegate.findActiveExpiredIds();
    }

    static String offerKey(UUID offerId) {
        return "offers:id:" + offerId;
    }

    private Optional<OfferSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, OfferSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }

    private Optional<List<OfferSnapshot>> readList(String key) {
        try {
            return cache.get(key).map(json -> {
                OfferSnapshot[] snapshots = CacheJson.read(json, OfferSnapshot[].class);
                return List.of(snapshots);
            });
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
