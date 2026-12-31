package com.letraaletra.api.features.offers.infrastructure.cache;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OfferReward;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.features.reward.domain.HardGemsReward;
import com.letraaletra.api.features.reward.domain.ItemGrantReward;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.ImmediateTransactionSynchronizationRegistry;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedOfferRepository Unit Tests")
class CachedOfferRepositoryTest {

    private InMemoryCachePort cache;
    private FakeOfferRepository delegate;
    private CachedOfferRepository repository;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        delegate = new FakeOfferRepository();
        repository = new CachedOfferRepository(delegate, cache,
                new AfterCommitRunner(new ImmediateTransactionSynchronizationRegistry()));
    }

    private Offer sampleOffer() {
        return Offer.restore(
                UUID.randomUUID(),
                "Pacote gems",
                CoinType.HARD,
                BigDecimal.valueOf(10),
                List.of(new OfferReward(UUID.randomUUID(), new HardGemsReward(100))),
                true,
                false,
                false,
                null,
                null);
    }

    @Test
    @DisplayName("getActiveOffers em hit nao chama o delegate")
    void activeOffersHitShouldSkipDelegate() {
        Offer offer = sampleOffer();
        cache.set(CachedOfferRepository.ACTIVE_KEY,
                com.letraaletra.api.shared.infrastructure.cache.CacheJson.write(
                        List.of(OfferSnapshot.fromDomain(offer))),
                CachedOfferRepository.OFFER_TTL);

        List<Offer> result = repository.getActiveOffers();

        assertEquals(1, result.size());
        assertEquals(offer.getOfferId(), result.get(0).getOfferId());
        assertEquals(0, delegate.getActiveCalls.get());
    }

    @Test
    @DisplayName("getActiveOffers em miss grava e devolve do delegate")
    void activeOffersMissShouldStore() {
        Offer offer = sampleOffer();
        delegate.put(offer);

        List<Offer> result = repository.getActiveOffers();

        assertEquals(1, result.size());
        assertEquals(1, delegate.getActiveCalls.get());
        assertTrue(cache.contains(CachedOfferRepository.ACTIVE_KEY));
    }

    @Test
    @DisplayName("save deve evictar lista ativa e detalhe")
    void saveShouldEvictActiveAndDetail() {
        Offer offer = sampleOffer();
        delegate.put(offer);
        cache.set(CachedOfferRepository.ACTIVE_KEY, "x", CachedOfferRepository.OFFER_TTL);
        cache.set(CachedOfferRepository.offerKey(offer.getOfferId()), "y", CachedOfferRepository.OFFER_TTL);

        repository.save(offer);

        assertEquals(1, delegate.saveCalls.get());
        assertFalse(cache.contains(CachedOfferRepository.ACTIVE_KEY));
        assertFalse(cache.contains(CachedOfferRepository.offerKey(offer.getOfferId())));
    }

    @Test
    @DisplayName("expireOffers deve evictar a lista ativa")
    void expireOffersShouldEvictActive() {
        cache.set(CachedOfferRepository.ACTIVE_KEY, "x", CachedOfferRepository.OFFER_TTL);

        repository.expireOffers();

        assertFalse(cache.contains(CachedOfferRepository.ACTIVE_KEY));
    }

    private static final class FakeOfferRepository implements OfferRepository {

        private final Map<UUID, Offer> offers = new ConcurrentHashMap<>();
        private final AtomicInteger getActiveCalls = new AtomicInteger();
        private final AtomicInteger saveCalls = new AtomicInteger();

        void put(Offer offer) {
            offers.put(offer.getOfferId(), offer);
        }

        @Override
        public void save(Offer offer) {
            saveCalls.incrementAndGet();
            offers.put(offer.getOfferId(), offer);
        }

        @Override
        public PageResult<Offer> get(OffersPage page) {
            return new PageResult<>(List.copyOf(offers.values()), offers.size(), page.page(), page.size(), page.sort());
        }

        @Override
        public List<Offer> getActiveOffers() {
            getActiveCalls.incrementAndGet();
            return List.copyOf(offers.values());
        }

        @Override
        public Optional<Offer> findById(UUID offerId) {
            return Optional.ofNullable(offers.get(offerId));
        }

        @Override
        public void delete(Offer offer) {
            offers.remove(offer.getOfferId());
        }

        @Override
        public void expireOffers() {
        }

        @Override
        public List<UUID> findActiveExpiredIds() {
            return List.of();
        }
    }
}
