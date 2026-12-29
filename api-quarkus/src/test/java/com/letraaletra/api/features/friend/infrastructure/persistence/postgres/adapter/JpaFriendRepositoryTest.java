package com.letraaletra.api.features.friend.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendsPage;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de friend: JPQLs preservadas,
 * find resolve duplicatas deterministico (PENDING primeiro, requestDate DESC).
 */
@QuarkusTest
@DisplayName("JpaFriendRepository (Quarkus/Postgres)")
class JpaFriendRepositoryTest {

    @Inject
    JpaFriendRepository repository;

    @Inject
    JpaUserRepository userRepository;

    @Test
    @DisplayName("save pending -> find simetrico; accept -> getFriends lista")
    void friend_ShouldRoundTripAndList() {
        UUID a = persistUser("fa");
        UUID b = persistUser("fb");

        Friend friend = Friend.create(a, b);
        repository.save(friend);

        Optional<Friend> found = repository.find(a, b);
        assertTrue(found.isPresent());
        assertEquals(friend.getUserId1(), found.get().getUserId1());
        assertTrue(repository.find(b, a).isPresent());

        assertTrue(repository.getFriends(a, new FriendsPage(0, 10, SortSpec.unsorted())).content().isEmpty());
        assertEquals(1, repository.getPendingRequests(b).size());
        assertEquals(1, repository.getSentPendingRequests(a).size());

        // save (merge) aceitando: o receptor aceita a solicitacao pendente.
        friend.accept(b);
        repository.save(friend);

        PageResult<Friend> accepted = repository.getFriends(a,
                new FriendsPage(0, 10, SortSpec.unsorted()));
        assertEquals(1, accepted.content().size());
        assertEquals(1, accepted.getTotalElements());
        assertTrue(repository.getPendingRequests(b).isEmpty());
    }

    @Test
    @DisplayName("find de par inexistente retorna vazio")
    void findUnknown_ShouldBeEmpty() {
        assertTrue(repository.find(UUID.randomUUID(), UUID.randomUUID()).isEmpty());
    }

    private UUID persistUser(String prefix) {
        String s = suffix();
        String username = prefix + s.substring(0, 6);
        User user = User.create(username, prefix + s + "@t.local", "hash-" + s, null);
        userRepository.save(user);
        return user.getUserId();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
