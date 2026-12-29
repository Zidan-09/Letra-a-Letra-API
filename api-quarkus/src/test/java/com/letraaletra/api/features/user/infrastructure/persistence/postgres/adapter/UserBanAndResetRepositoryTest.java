package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.ban.BanHistory;
import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.features.user.domain.reset.PasswordResetCode;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fase 4 (Quarkus/Postgres): cobre @Query JPQL (ban ativo) e @Modifying (invalidate). */
@QuarkusTest
@DisplayName("JpaBanHistory/JpaPasswordResetCode (Quarkus/Postgres)")
class UserBanAndResetRepositoryTest {

    @Inject
    JpaBanHistoryRepository banRepository;

    @Inject
    JpaPasswordResetCodeRepository resetRepository;

    @Inject
    JpaUserRepository users;

    @Inject
    jakarta.transaction.UserTransaction userTransaction;

    // FKs reais do schema: ban_history/reset -> "user".
    private UUID persistedUserId() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var user = com.letraaletra.api.features.user.domain.User.create(
                "banx_" + suffix, "banx_" + suffix + "@test.local", "hash", null);
        users.save(user);
        return user.getUserId();
    }

    @Test
    @DisplayName("BanHistory: save + findById + findActiveByUserId")
    void banHistory_ShouldRoundTrip() {
        UUID userId = persistedUserId();
        // ban_history.admin_id e FK para admin no schema real; um ban de
        // sistema (adminId nulo) exercita a mesma persistencia sem admin pai.
        BanHistory ban = BanHistory.restore(
                UUID.randomUUID(), userId, null, "abuso", BanType.TEMPORARY,
                java.time.LocalDateTime.now(), java.time.LocalDateTime.now().plusHours(1), null, null);
        banRepository.save(ban);

        assertTrue(banRepository.findById(ban.getId()).isPresent());
        Optional<BanHistory> active = banRepository.findActiveByUserId(userId);
        assertTrue(active.isPresent());
        assertEquals(ban.getId(), active.get().getId());
        assertTrue(banRepository.findActiveByUserId(UUID.randomUUID()).isEmpty());
    }

    @Test
    @DisplayName("PasswordResetCode: save + findActive... + invalidateAllByUserId (@Modifying)")
    void resetCode_ShouldInvalidateAll() throws Exception {
        UUID userId = persistedUserId();
        PasswordResetCode code = PasswordResetCode.create(userId, "hash-code-" + userId);
        resetRepository.save(code);
        assertTrue(resetRepository.findActiveByUserId(userId).isPresent());

        // Cada chamada de adapter roda em sua propria transacao (como um
        // request real): sem isso o EntityManager de escopo de teste
        // devolveria a entidade gerenciada em memoria apos o UPDATE.
        userTransaction.begin();
        resetRepository.invalidateAllByUserId(userId);
        userTransaction.commit();

        assertTrue(resetRepository.findActiveByUserId(userId).isEmpty());
        Optional<PasswordResetCode> reloaded = resetRepository.findById(code.getId());
        assertTrue(reloaded.isPresent());
        assertTrue(reloaded.get().isUsed());
        assertFalse(resetRepository.findById(UUID.randomUUID()).isPresent());
    }
}
