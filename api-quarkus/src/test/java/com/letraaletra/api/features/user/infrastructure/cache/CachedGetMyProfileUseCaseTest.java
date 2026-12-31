package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.user.application.input.GetMyProfileInput;
import com.letraaletra.api.features.user.application.output.EquippedItem;
import com.letraaletra.api.features.user.application.output.GetMyProfileOutput;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedGetMyProfileUseCase Unit Tests")
class CachedGetMyProfileUseCaseTest {

    private InMemoryCachePort cache;
    private FakeGetMyProfile delegate;
    private CachedGetMyProfileUseCase useCase;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        delegate = new FakeGetMyProfile();
        useCase = new CachedGetMyProfileUseCase(delegate, cache);
    }

    @Test
    @DisplayName("miss grava snapshot sem segredos e hit nao chama o delegate")
    void missShouldStoreSecretFreeSnapshotAndHitShouldSkipDelegate() {
        UUID userId = UUID.randomUUID();
        User user = User.create("nick", "nick@example.com", "hash-secreto", "google-123");
        EquippableItem avatar = EquippableItem.create(
                "Avatar", EquippableContext.PROFILE, EquippableCategory.AVATAR, "/assets/avatar.png");
        UserItem owned = UserItem.restore(
                user.getUserId(), avatar.getId(), 1, true, LocalDateTime.now(), null);
        delegate.output = new GetMyProfileOutput(user, List.of(new EquippedItem(owned, avatar)));

        GetMyProfileOutput first = useCase.execute(new GetMyProfileInput(userId));

        assertEquals(1, delegate.calls.get());
        String key = UserCacheKeys.profileKey(userId, UserCacheKeys.itemsVersion(cache));
        assertTrue(cache.contains(key));
        String json = cache.get(key).orElseThrow();
        assertFalse(json.contains("hash-secreto"));
        assertFalse(json.contains("google-123"));
        assertFalse(json.contains("passwordHash"));
        assertFalse(json.contains("googleId"));
        assertFalse(json.contains("tokenVersion"));

        GetMyProfileOutput second = useCase.execute(new GetMyProfileInput(userId));

        assertEquals(1, delegate.calls.get());
        assertEquals(user.getUserId(), second.user().getUserId());
        assertEquals("nick", second.user().getUsername());
        assertNull(second.user().getPasswordHash());
        assertNull(second.user().getTokenVersion());
        assertNull(second.user().getGoogleId());
        assertEquals(1, second.equipped().size());
        assertEquals(avatar.getId(), second.equipped().get(0).item().getId());
        assertEquals(first.user().getUserId(), second.user().getUserId());
    }

    @Test
    @DisplayName("snapshot serializa sem campos secretos (round-trip)")
    void snapshotRoundTripShouldNotContainSecrets() {
        User user = User.create("nick2", "n2@example.com", "hash2", "g2");
        UserProfileSnapshot snapshot = UserProfileSnapshot.fromOutput(
                new GetMyProfileOutput(user, List.of()));

        String json = CacheJson.write(snapshot);

        assertFalse(json.contains("hash2"));
        assertFalse(json.contains("\"g2\""));
        assertEquals(user.getUserId(), snapshot.toOutput().user().getUserId());
    }

    @Test
    @DisplayName("chaves de usuarios distintos nao colidem")
    void differentUsersShouldNotCollide() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        delegate.output = new GetMyProfileOutput(
                User.create("a", "a@example.com", "h", null), List.of());

        useCase.execute(new GetMyProfileInput(a));
        useCase.execute(new GetMyProfileInput(b));

        assertEquals(2, delegate.calls.get());
        assertTrue(cache.contains(UserCacheKeys.profileKey(a, "0")));
        assertTrue(cache.contains(UserCacheKeys.profileKey(b, "0")));
    }

    private static final class FakeGetMyProfile implements UseCase<GetMyProfileInput, GetMyProfileOutput> {
        private final AtomicInteger calls = new AtomicInteger();
        private GetMyProfileOutput output;

        @Override
        public GetMyProfileOutput execute(GetMyProfileInput input) {
            calls.incrementAndGet();
            return output;
        }
    }
}
