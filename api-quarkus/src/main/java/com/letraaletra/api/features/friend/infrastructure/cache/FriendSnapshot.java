package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** Snapshot serializavel de {@link Friend} (REDIS_CACHE_PLAN.md Fase 5). */
public record FriendSnapshot(
        UUID userId1,
        UUID userId2,
        FriendStatus status,
        LocalDateTime requestDate
) {

    public static FriendSnapshot fromDomain(Friend friend) {
        return new FriendSnapshot(
                friend.getUserId1(),
                friend.getUserId2(),
                friend.getStatus(),
                friend.getRequestDate());
    }

    public Friend toDomain() {
        return Friend.restore(userId1, userId2, status, requestDate);
    }
}
