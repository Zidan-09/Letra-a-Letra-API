package com.letraaletra.api.features.offers.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OfferReward;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de offers: {@code sp_offer_*}
 * via JDBC + fallback EM; {@code expireOffers} bulk JPQL com flush/clear.
 */
@QuarkusTest
@DisplayName("JpaOfferRepository (Quarkus/Postgres)")
class JpaOfferRepositoryTest {

    @Inject
    JpaOfferRepository repository;

    @Test
    @DisplayName("save + findById/getActiveOffers (criada ativa via enable)")
    void saveAndFind_ShouldRoundTrip() {
        Offer offer = newOffer("Offer " + suffix(), false, 0);
        offer.enable();
        repository.save(offer);

        Optional<Offer> found = repository.findById(offer.getOfferId());
        assertTrue(found.isPresent());
        assertEquals(offer.getTitle(), found.get().getTitle());
        assertTrue(repository.getActiveOffers().stream()
                .anyMatch(o -> o.getOfferId().equals(offer.getOfferId())));
    }

    @Test
    @DisplayName("get paginado com total consistente")
    void get_ShouldPage() {
        Offer offer = newOffer("PageOffer " + suffix(), false, 0);
        repository.save(offer);

        // DB compartilhado pode passar de 50 ofertas: ordena por createdAt DESC
        // para a entidade recem-criada cair na primeira pagina.
        PageResult<Offer> page = repository.get(new OffersPage(0, 50,
                SortSpec.by(SortSpec.Order.desc("createdAt"))));
        assertTrue(page.getTotalElements() >= 1);
        assertTrue(page.content().stream().anyMatch(o -> o.getOfferId().equals(offer.getOfferId())));

        PageResult<Offer> far = repository.get(new OffersPage(99999, 10, SortSpec.unsorted()));
        assertTrue(far.content().isEmpty());
    }

    @Test
    @DisplayName("oferta expirada: findActiveExpiredIds + expireOffers desativa")
    void expiredOffer_ShouldBeExpired() {
        Offer active = newOffer("Soon " + suffix(), true, 1);
        active.enable();
        repository.save(active);

        Offer expired = Offer.restore(UUID.randomUUID(), "Expired " + suffix(), CoinType.SOFT,
                new BigDecimal("10"),
                List.of(new OfferReward(UUID.randomUUID(), new SoftCoinsReward(5))),
                true, false, true,
                LocalDateTime.now().minusMinutes(5), LocalDateTime.now().minusHours(1));
        repository.save(expired);

        List<UUID> expiredIds = repository.findActiveExpiredIds();
        assertTrue(expiredIds.contains(expired.getOfferId()));
        assertFalse(expiredIds.contains(active.getOfferId()));

        repository.expireOffers();
        assertFalse(repository.findActiveExpiredIds().contains(expired.getOfferId()));
        Optional<Offer> after = repository.findById(expired.getOfferId());
        assertTrue(after.isPresent());
        assertFalse(after.get().isActive());
    }

    private Offer newOffer(String title, boolean hasExpiration, long expiresIn) {
        return Offer.create(title, CoinType.SOFT, new BigDecimal("100"),
                List.of(new OfferReward(UUID.randomUUID(), new SoftCoinsReward(10))),
                true, hasExpiration, expiresIn);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
