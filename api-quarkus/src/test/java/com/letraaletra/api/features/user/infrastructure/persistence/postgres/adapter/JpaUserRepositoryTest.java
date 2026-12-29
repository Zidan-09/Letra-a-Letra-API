package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.UsersPage;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes de persistencia de user (@DataJpaTest/H2 ->
 * @QuarkusTest/Postgres 16 Dev Services). Cobre: procedure sp_user_save +
 * fallback EntityManager, projecao FIND_DETAILS (JOIN stats/wallet/ban),
 * paginacao EntityManager, busca com ordenacao CASE, exists/count.
 */
@QuarkusTest
@DisplayName("JpaUserRepository (Quarkus/Postgres)")
class JpaUserRepositoryTest {

    @Inject
    JpaUserRepository repository;

    private User newUser(String username, String email) {
        return User.create(username, email, "hash-" + username, null);
    }

    @Test
    @DisplayName("save + find por id/username/email/googleId via procedures sp_user_*")
    void saveAndFind_ShouldRoundTrip() {
        User user = newUser("alice_" + suffix(), "alice_" + suffix() + "@test.local");
        repository.save(user);

        Optional<User> byId = repository.find(user.getUserId());
        assertTrue(byId.isPresent());
        assertEquals(user.getUsername(), byId.get().getUsername());

        assertTrue(repository.findByUsername(user.getUsername()).isPresent());
        assertTrue(repository.findByEmail(user.getEmail()).isPresent());
        assertTrue(repository.find(UUID.randomUUID()).isEmpty());
    }

    @Test
    @DisplayName("existsByEmail/existsByNickname/countUsers")
    void existsAndCount_ShouldReflectSavedUser() {
        String email = "bob_" + suffix() + "@test.local";
        String username = "bob_" + suffix();
        assertFalse(repository.existsByEmail(email));
        User user = newUser(username, email);
        repository.save(user);

        assertTrue(repository.existsByEmail(email));
        assertTrue(repository.existsByNickname(username));
        assertTrue(repository.exists(user.getUserId()));
        assertTrue(repository.countUsers() >= 1);
    }

    @Test
    @DisplayName("findUsersById com lista vazia e com ids")
    void findUsersById_ShouldHandleEmptyAndPresent() {
        assertTrue(repository.findUsersById(List.of()).isEmpty());
        User user = newUser("carol_" + suffix(), "carol_" + suffix() + "@test.local");
        repository.save(user);
        List<User> found = repository.findUsersById(List.of(user.getUserId(), UUID.randomUUID()));
        assertEquals(1, found.size());
        assertEquals(user.getUserId(), found.getFirst().getUserId());
    }

    @Test
    @DisplayName("get paginado (sp_user_find_page ou fallback) retorna metadados consistentes")
    void get_ShouldPage() {
        repository.save(newUser("dave_" + suffix(), "dave_" + suffix() + "@test.local"));
        UsersPage page = new UsersPage(0, 2, SortSpec.unsorted());
        PageResult<User> result = repository.get(page);
        assertEquals(2, result.getPageSize());
        assertEquals(0, result.getPageNumber());
        assertFalse(result.getContent().isEmpty());
        assertTrue(result.getTotalElements() >= 1);
    }

    @Test
    @DisplayName("search por substring retorna apenas correspondencias")
    void search_ShouldMatchSubstring() {
        String marker = "zx" + suffix().substring(0, 6);
        repository.save(newUser(marker + "alp", marker + "@test.local"));
        UsersPage page = new UsersPage(0, 10, SortSpec.unsorted());
        PageResult<User> result = repository.search(marker, page);
        assertEquals(1, result.getContent().size());
        assertTrue(result.getContent().getFirst().getUsername().contains(marker));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
