package com.letraaletra.api.features.user.infrastructure.presentation.mapper;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.FriendProfileMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.FriendResponseMapper;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OnlineFlagMapperTest {

    private User persistedStyleUser(UUID id, String username) {
        User created = User.create(username, username + "@t.local", "hash", null);
        return User.restore(
                id,
                created.getUsername(),
                created.getEmail(),
                created.getPasswordHash(),
                created.getTokenVersion(),
                created.getGoogleId(),
                created.getCurrentGameId(),
                created.getBanInfo(),
                created.getStats(),
                created.getWallet(),
                created.getActiveEffects(),
                created.getCreatedAt()
        );
    }

    private WsConnectionRegistry registryWithOnline(Set<UUID> onlineIds) {
        return new WsConnectionRegistry() {
            @Override
            public void save(com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext session) {
            }

            @Override
            public java.util.Optional<io.quarkus.websockets.next.Connection> findByUserId(UUID userId) {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<io.quarkus.websockets.next.Connection> find(String sessionId) {
                return java.util.Optional.empty();
            }

            @Override
            public void remove(com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext session) {
            }

            @Override
            public long playersOnline() {
                return 0;
            }

            @Override
            public boolean isOnline(UUID userID) {
                return userID != null && onlineIds.contains(userID);
            }
        };
    }

    @Test
    @DisplayName("UserResponse carrega online do registro WS; sem registro fica false")
    void userResponseOnlineFlag() {
        UUID onlineId = UUID.randomUUID();
        UUID offlineId = UUID.randomUUID();
        WsConnectionRegistry registry = registryWithOnline(Set.of(onlineId));

        assertTrue(UserResponseMapper.toResponse(persistedStyleUser(onlineId, "on1"), List.of(), true).online());
        assertFalse(UserResponseMapper.toResponse(persistedStyleUser(offlineId, "off1"), List.of(), false).online());
        assertFalse(UserResponseMapper.toResponse(persistedStyleUser(onlineId, "on1"), List.of()).online());
        assertTrue(registry.isOnline(onlineId));
        assertFalse(registry.isOnline(offlineId));
    }

    @Test
    @DisplayName("FriendProfile do amigo carrega online do registro WS")
    void friendProfileOnlineFlag() {
        UUID viewerId = UUID.randomUUID();
        UUID friendId = UUID.randomUUID();
        User friendUser = persistedStyleUser(friendId, "friend1");
        Friend friendship = Friend.create(viewerId, friendId);
        WsConnectionRegistry registry = registryWithOnline(Set.of(friendId));

        var profile = FriendResponseMapper.toResponse(
                friendship, viewerId, Map.of(friendId, friendUser), Map.of(), registry).profile();

        assertTrue(profile.online());
        assertFalse(FriendProfileMapper.toResponse(friendUser, List.of()).online());
    }
}
