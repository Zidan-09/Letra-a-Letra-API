package com.letraaletra.api.features.transaction.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.transaction.domain.OperationType;
import com.letraaletra.api.features.transaction.domain.Transaction;
import com.letraaletra.api.features.transaction.domain.TransactionReason;
import com.letraaletra.api.features.transaction.domain.TransactionsPage;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de transaction: JPQL
 * FIND_DETAILS (JOIN user/offer/level/admin) preservada, contagem separada.
 */
@QuarkusTest
@DisplayName("JpaTransactionRepository (Quarkus/Postgres)")
class JpaTransactionRepositoryTest {

    @Inject
    JpaTransactionRepository repository;

    @Inject
    JpaUserRepository userRepository;

    @Test
    @DisplayName("save + find (FIND_DETAILS JOIN user) + hasPurchasedOffer")
    void saveAndFind_ShouldRoundTrip() {
        String s = suffix();
        User user = User.create("tx" + s.substring(0, 6), "tx" + s + "@t.local", "hash-" + s, null);
        userRepository.save(user);

        UUID offerId = UUID.randomUUID();
        Transaction tx = Transaction.create(user.getUserId(), CoinType.SOFT, 100, 500, 400,
                OperationType.DEBIT, TransactionReason.SHOP_PURCHASE, offerId);
        Transaction saved = repository.save(tx);
        assertEquals(tx.transactionId(), saved.transactionId());

        var details = repository.find(tx.transactionId());
        assertTrue(details.isPresent());
        assertEquals(user.getUsername(), details.get().username());
        assertEquals(TransactionReason.SHOP_PURCHASE, details.get().reason());

        assertTrue(repository.existsOfferPurchase(user.getUserId(), offerId));
        assertFalse(repository.existsOfferPurchase(user.getUserId(), UUID.randomUUID()));
    }

    @Test
    @DisplayName("get/getByUserId paginados com total consistente")
    void searches_ShouldPage() {
        String s = suffix();
        User user = User.create("ty" + s.substring(0, 6), "ty" + s + "@t.local", "hash-" + s, null);
        userRepository.save(user);
        Transaction tx = Transaction.create(user.getUserId(), CoinType.HARD, 5, 10, 15,
                OperationType.CREDIT, TransactionReason.ADMIN_GIVE, UUID.randomUUID());
        repository.save(tx);

        PageResult<com.letraaletra.api.features.transaction.domain.TransactionDetails> byUser = repository.getByUserId(user.getUserId(),
                new TransactionsPage(0, 10, SortSpec.unsorted()));
        assertEquals(1, byUser.getTotalElements());
        // base compartilhada suja (>100 tx): nao assinar presenca em pagina 0
        // global sem sort; verificar no resultado filtrado por usuario.
        assertTrue(byUser.content().stream()
                .anyMatch(d -> d.transactionId().equals(tx.transactionId())));

        PageResult<com.letraaletra.api.features.transaction.domain.TransactionDetails> all = repository.get(new TransactionsPage(0, 100, SortSpec.unsorted()));
        assertTrue(all.getTotalElements() >= 1);

        PageResult<com.letraaletra.api.features.transaction.domain.TransactionDetails> far = repository.getByUserId(user.getUserId(),
                new TransactionsPage(99999, 10, SortSpec.unsorted()));
        assertTrue(far.content().isEmpty());
        assertEquals(1, far.getTotalElements());
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
