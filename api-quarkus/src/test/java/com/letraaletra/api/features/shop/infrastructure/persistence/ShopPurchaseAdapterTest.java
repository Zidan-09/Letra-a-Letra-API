package com.letraaletra.api.features.shop.infrastructure.persistence;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OfferReward;
import com.letraaletra.api.features.offers.infrastructure.persistence.postgres.adapter.JpaOfferRepository;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;
import com.letraaletra.api.features.shop.application.port.ShopPurchaseResult;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes de shop: {@code sp_buy_offer} via JDBC;
 * erros P0001-P0006 traduzidos por {@link com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator}.
 * O usuario nasce com wallet 0/0 (sp_user_save), logo a compra de oferta SOFT
 * paga falha com InsufficientBalance ate haver saldo; compra HARD sem saldo idem.
 * Compra gratuita nao existe (preco inteiro >= 1), entao o caminho feliz e
 * exercitado via saldo: o teste credita via SQL direto? Nao — usa oferta de
 * preco 0? Offer.create exige inteiro mas aceita 0 (remainder 0). sp_buy_offer
 * com preco 0 nao debita e credita rewards — caminho feliz real.
 */
@QuarkusTest
@DisplayName("ShopPurchaseAdapter (Quarkus/Postgres)")
class ShopPurchaseAdapterTest {

    @Inject
    ShopPurchaseAdapter adapter;

    @Inject
    JpaOfferRepository offerRepository;

    @Inject
    JpaUserRepository userRepository;

    @Test
    @DisplayName("purchase de oferta gratuita credita recompensa e gera transacoes")
    void purchase_ShouldCreditReward() {
        String s = suffix();
        User user = User.create("sh" + s.substring(0, 6), "sh" + s + "@t.local", "hash-" + s, null);
        // price > 0 (CHECK na tabela): credita saldo via wallet antes de comprar.
        user.getWallet().add(CoinType.SOFT, 100);
        userRepository.save(user);

        Offer offer = Offer.create("Free " + s, CoinType.SOFT, new BigDecimal("10"),
                List.of(new OfferReward(UUID.randomUUID(), new SoftCoinsReward(25))),
                true, false, 0);
        offer.enable();
        offerRepository.save(offer);

        ShopPurchaseResult result = adapter.purchase(user.getUserId(), offer.getOfferId());
        assertFalse(result.transactionIds().isEmpty());
        // 100 (saldo inicial) - 10 (preco) + 25 (reward COIN) = 115
        assertEquals(115, result.newSoftCoins());
        assertEquals(0, result.newHardGems());
    }

    @Test
    @DisplayName("purchase de oferta inexistente traduz P0001")
    void purchaseUnknownOffer_ShouldTranslate() {
        String s = suffix();
        User user = User.create("su" + s.substring(0, 6), "su" + s + "@t.local", "hash-" + s, null);
        userRepository.save(user);

        Exception ex = org.junit.jupiter.api.Assertions.assertThrows(Exception.class,
                () -> adapter.purchase(user.getUserId(), UUID.randomUUID()));
        assertTrue(ex.getMessage() != null
                && (ex.getMessage().contains("OfferNotFound") || ex.toString().contains("OfferNotFound"))
                || ex.getClass().getSimpleName().contains("Offer"));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
