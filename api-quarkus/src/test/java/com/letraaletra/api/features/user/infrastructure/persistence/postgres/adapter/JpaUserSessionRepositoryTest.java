package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.session.SessionRevocationReason;
import com.letraaletra.api.features.user.domain.session.UserSession;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) de {@code JpaUserSessionRepositoryTest} (@DataJpaTest/H2
 * -> @QuarkusTest/Postgres 16 via Dev Services). Mesmo comportamento esperado.
 */
@QuarkusTest
@DisplayName("JpaUserSessionRepository (Quarkus/Postgres)")
class JpaUserSessionRepositoryTest {

    @Inject
    JpaUserSessionRepository repository;

    @Inject
    JpaUserRepository users;

    // O schema Postgres real tem FK user_session.user_id -> "user"
    // (o H2 dos @DataJpaTest nao validava FKs). Cria o usuario pai antes.
    private UUID persistedUserId() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var user = com.letraaletra.api.features.user.domain.User.create(
                "sess_" + suffix, "sess_" + suffix + "@test.local", "hash", null);
        users.save(user);
        return user.getUserId();
    }

    private UserSession newSession(UUID userId, String currentHash) {
        LocalDateTime now = LocalDateTime.now();
        return UserSession.create(userId, currentHash, now, now.plusDays(90));
    }

    @Test
    @DisplayName("Deve persistir e recuperar a sessao por usuario e por hash do token")
    void saveAndFind_ShouldPersistSession() {
        UUID userId = persistedUserId();
        String hash = "hash-" + userId;
        repository.save(newSession(userId, hash));

        Optional<UserSession> byUser = repository.findByUserId(userId);
        assertTrue(byUser.isPresent());
        assertEquals(hash, byUser.get().getCurrentTokenHash());

        Optional<UserSession> byHash = repository.findByTokenHashForUpdate(hash);
        assertTrue(byHash.isPresent());
        assertEquals(userId, byHash.get().getUserId());
    }

    @Test
    @DisplayName("Deve localizar a sessao pelo hash do token anterior")
    void findByTokenHash_ShouldMatchPreviousHash() {
        UUID userId = persistedUserId();
        String hashA = "hash-a-" + userId;
        String hashB = "hash-b-" + userId;
        LocalDateTime now = LocalDateTime.now();
        UserSession session = UserSession.create(userId, hashA, now.minusMinutes(10), now.plusDays(90));
        session.rotate(hashB, now, now.plusDays(90));
        repository.save(session);

        Optional<UserSession> byPrevious = repository.findByTokenHashForUpdate(hashA);
        assertTrue(byPrevious.isPresent());
        assertEquals(hashB, byPrevious.get().getCurrentTokenHash());

        assertTrue(repository.findByTokenHashForUpdate("unknown-hash-" + userId).isEmpty());
    }

    @Test
    @DisplayName("Deve persistir revogacao e motivo")
    void save_ShouldPersistRevocation() {
        UUID userId = persistedUserId();
        UserSession session = newSession(userId, "hash-revoke-" + userId);
        session.revoke(SessionRevocationReason.LOGOUT, LocalDateTime.now());
        repository.save(session);

        Optional<UserSession> reloaded = repository.findByUserId(userId);
        assertTrue(reloaded.isPresent());
        assertTrue(reloaded.get().isRevoked());
        assertEquals(SessionRevocationReason.LOGOUT, reloaded.get().getRevocationReason());
    }

    @Test
    @DisplayName("findByUserIdForUpdate deve retornar vazio para usuario inexistente")
    void findByUserIdForUpdate_ShouldBeEmptyWhenMissing() {
        assertTrue(repository.findByUserIdForUpdate(UUID.randomUUID()).isEmpty());
        assertFalse(repository.findByUserId(UUID.randomUUID()).isPresent());
    }
}
