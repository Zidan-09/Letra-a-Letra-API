package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.application.input.GetFriendListInput;
import com.letraaletra.api.features.friend.application.input.GetFriendPendingRequestsInput;
import com.letraaletra.api.features.friend.application.input.GetSentPendingRequestsInput;
import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.features.friend.application.output.GetFriendPendingRequestsOutput;
import com.letraaletra.api.features.friend.application.output.GetSentPendingRequestsOutput;
import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendStatus;
import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.user.application.output.EquippedItem;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.BanInfo;
import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.features.user.domain.stats.UserStats;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Cached friend use cases (REDIS_CACHE_PLAN Fase 5)")
class CachedFriendUseCasesTest {

    private InMemoryCachePort cache;
    private final UUID viewer = UUID.randomUUID();
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
    }

    private User user(UUID id, String username, String passwordHash) {
        return User.restore(id, username, username + "@example.com", passwordHash,
                UUID.randomUUID(), "google-" + id, null, BanInfo.create(),
                UserStats.create(), null, null, LocalDateTime.now());
    }

    @Test
    @DisplayName("hit devolve snapshot sem chamar o delegate e sem segredos; miss grava")
    void friendListHitShouldSkipDelegateWithoutSecrets() {
        AtomicInteger calls = new AtomicInteger();
        Friend accepted = Friend.restore(viewer, alice, FriendStatus.ACCEPT, LocalDateTime.now());
        GetFriendListOutput expected = new GetFriendListOutput(
                PageResult.of(List.of(accepted), 1, 0, 10),
                Map.of(alice, user(alice, "alice", "super-hash-alice")),
                Map.of());
        var useCase = new CachedGetFriendListUseCase(input -> {
            calls.incrementAndGet();
            return expected;
        }, cache);

        useCase.execute(new GetFriendListInput(viewer, 0, 10, null));
        assertEquals(1, calls.get());

        String key = SocialCacheKeys.friendsKey(viewer,
                SocialCacheKeys.version(cache, SocialCacheKeys.friendsVersionKey(viewer)), 0, 10, "");
        assertTrue(cache.contains(key));
        String json = cache.get(key).orElseThrow();
        assertFalse(json.contains("super-hash-alice"));
        assertFalse(json.contains("passwordHash"));
        assertFalse(json.contains("googleId"));
        assertFalse(json.contains("tokenVersion"));

        GetFriendListOutput hit = useCase.execute(new GetFriendListInput(viewer, 0, 10, null));
        assertEquals(1, calls.get());
        assertEquals(1, hit.friends().getContent().size());
        assertEquals(alice, hit.friends().getContent().get(0).getUserId2());
        assertEquals("alice", hit.users().get(alice).getUsername());
    }

    @Test
    @DisplayName("isolamento: chave do viewer B nunca serve a lista de A")
    void viewerIsolation() {
        AtomicInteger calls = new AtomicInteger();
        var useCase = new CachedGetFriendListUseCase(input -> {
            calls.incrementAndGet();
            boolean isViewer = input.userId().equals(viewer);
            Friend friend = Friend.restore(input.userId(), isViewer ? alice : bob,
                    FriendStatus.ACCEPT, LocalDateTime.now());
            return new GetFriendListOutput(
                    PageResult.of(List.of(friend), 1, 0, 10),
                    Map.of(friend.getUserId2(), user(friend.getUserId2(), "other", "hash")),
                    Map.of());
        }, cache);

        GetFriendListOutput forViewer = useCase.execute(new GetFriendListInput(viewer, 0, 10, null));
        GetFriendListOutput forAlice = useCase.execute(new GetFriendListInput(alice, 0, 10, null));

        assertEquals(alice, forViewer.friends().getContent().get(0).getUserId2());
        assertEquals(bob, forAlice.friends().getContent().get(0).getUserId2());
        assertEquals(2, calls.get());
    }

    @Test
    @DisplayName("pending/sent: hit sem delegate, isolamento por viewer")
    void pendingAndSentShouldCachePerViewer() {
        AtomicInteger pendingCalls = new AtomicInteger();
        AtomicInteger sentCalls = new AtomicInteger();
        Friend request = Friend.restore(alice, viewer, FriendStatus.PENDING, LocalDateTime.now());
        var pending = new CachedGetFriendPendingRequestsUseCase(input -> {
            pendingCalls.incrementAndGet();
            return new GetFriendPendingRequestsOutput(List.of(request),
                    Map.of(alice, user(alice, "alice", "hash")), Map.of());
        }, cache);
        var sent = new CachedGetSentPendingRequestsUseCase(input -> {
            sentCalls.incrementAndGet();
            return new GetSentPendingRequestsOutput(List.of(request),
                    Map.of(alice, user(alice, "alice", "hash")));
        }, cache);

        pending.execute(new GetFriendPendingRequestsInput(viewer));
        GetFriendPendingRequestsOutput hit = pending.execute(new GetFriendPendingRequestsInput(viewer));
        assertEquals(1, pendingCalls.get());
        assertEquals(1, hit.requests().size());
        assertEquals("alice", hit.users().get(alice).getUsername());

        sent.execute(new GetSentPendingRequestsInput(viewer));
        sent.execute(new GetSentPendingRequestsInput(viewer));
        assertEquals(1, sentCalls.get());
    }

    @Test
    @DisplayName("regressao producao: ban achatado serializa em native e reconstrucao preserva o ban")
    void friendUserSnapshotShouldFlattenBanForNativeSerialization() {
        User banned = User.restore(alice, "alice", "alice@example.com", "hash",
                UUID.randomUUID(), "google-" + alice, null,
                BanInfo.restore(BanType.TEMPORARY, "abuso", LocalDateTime.now().plusDays(7)),
                UserStats.create(), null, null, LocalDateTime.now());

        FriendUserSnapshot snapshot = FriendUserSnapshot.fromDomain(banned);
        String json = CacheJson.write(snapshot);
        FriendUserSnapshot restored = CacheJson.read(json, FriendUserSnapshot.class);

        assertEquals(BanType.TEMPORARY, restored.banType());
        assertEquals("abuso", restored.banReason());
        assertEquals(BanType.TEMPORARY, restored.toDomain().getBanInfo().type());
        assertEquals("abuso", restored.toDomain().getBanInfo().reason());
        assertFalse(json.contains("BanInfo"));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> CacheJson.write(
                FriendViewsSnapshot.FriendList.fromOutput(new GetFriendListOutput(
                        PageResult.of(List.of(Friend.restore(viewer, alice, FriendStatus.ACCEPT, LocalDateTime.now())), 1, 0, 10),
                        Map.of(alice, banned), Map.of()))));
    }

    @Test
    @DisplayName("regressao producao: lista com equipados reais serializa e o hit reconstrói os itens")
    void friendListWithEquippedItemsShouldSerializeAndRoundTrip() {
        UUID itemId = UUID.randomUUID();
        EquippableItem item = EquippableItem.restore(itemId, "Moldura", 1, true,
                EquippableContext.PROFILE, EquippableCategory.FRAME, "frames/moldura.png");
        UserItem owned = UserItem.restore(alice, itemId, 1, true, LocalDateTime.now(), null);
        GetFriendListOutput expected = new GetFriendListOutput(
                PageResult.of(List.of(Friend.restore(viewer, alice, FriendStatus.ACCEPT, LocalDateTime.now())), 1, 0, 10),
                Map.of(alice, user(alice, "alice", "hash")),
                Map.of(alice, List.of(new EquippedItem(owned, item))));
        AtomicInteger calls = new AtomicInteger();
        var useCase = new CachedGetFriendListUseCase(input -> {
            calls.incrementAndGet();
            return expected;
        }, cache);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                () -> useCase.execute(new GetFriendListInput(viewer, 0, 10, null)));
        assertEquals(1, calls.get());

        GetFriendListOutput hit = useCase.execute(new GetFriendListInput(viewer, 0, 10, null));
        assertEquals(1, calls.get());
        assertEquals(1, hit.equippedByUser().get(alice).size());
        assertEquals(itemId, hit.equippedByUser().get(alice).get(0).item().getId());
        assertEquals("Moldura", hit.equippedByUser().get(alice).get(0).item().getName());
        assertTrue(hit.equippedByUser().get(alice).get(0).owned().isEquipped());
    }

    @Test
    @DisplayName("snapshot JSON nao contem segredos em nenhuma das tres visoes")
    void snapshotsShouldNotContainSecrets() {
        var list = FriendViewsSnapshot.FriendList.fromOutput(new GetFriendListOutput(
                PageResult.of(List.of(Friend.restore(viewer, alice, FriendStatus.ACCEPT, LocalDateTime.now())), 1, 0, 10),
                Map.of(alice, user(alice, "alice", "super-hash-alice")), Map.of()));
        var pending = FriendViewsSnapshot.PendingReceived.fromOutput(new GetFriendPendingRequestsOutput(
                List.of(Friend.restore(alice, viewer, FriendStatus.PENDING, LocalDateTime.now())),
                Map.of(alice, user(alice, "alice", "super-hash-alice")), Map.of()));
        var sent = FriendViewsSnapshot.PendingSent.fromOutput(new GetSentPendingRequestsOutput(
                List.of(Friend.restore(viewer, alice, FriendStatus.PENDING, LocalDateTime.now())),
                Map.of(alice, user(alice, "alice", "super-hash-alice"))));

        for (String json : List.of(CacheJson.write(list), CacheJson.write(pending), CacheJson.write(sent))) {
            assertFalse(json.contains("super-hash-alice"));
            assertFalse(json.contains("passwordHash"));
            assertFalse(json.contains("googleId"));
            assertFalse(json.contains("tokenVersion"));
        }
    }
}
