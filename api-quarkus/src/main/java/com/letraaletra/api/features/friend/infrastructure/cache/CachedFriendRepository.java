package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendsPage;
import com.letraaletra.api.features.friend.domain.repository.FriendRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador somente-escrita de {@link FriendRepository} (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Leituras delegam sem cachear (o cache vive nos casos de uso de
 * leitura). {@code save} e o ponto unico de convergencia de
 * send/accept/reject/remove/cancel: bumpa after-commit a versao de
 * amizades dos <b>dois</b> lados, invalidando lista/pendencias de ambos
 * sem enumerar paginas.</p>
 */
public class CachedFriendRepository implements FriendRepository {

    private final FriendRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedFriendRepository(FriendRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public void save(Friend friend) {
        delegate.save(friend);
        if (friend == null) {
            return;
        }
        UUID userId1 = friend.getUserId1();
        UUID userId2 = friend.getUserId2();
        afterCommit.run(() -> {
            cache.increment(SocialCacheKeys.friendsVersionKey(userId1));
            cache.increment(SocialCacheKeys.friendsVersionKey(userId2));
        });
    }

    @Override
    public PageResult<Friend> getFriends(UUID userId, FriendsPage page) {
        return delegate.getFriends(userId, page);
    }

    @Override
    public List<Friend> getPendingRequests(UUID userId) {
        return delegate.getPendingRequests(userId);
    }

    @Override
    public List<Friend> getSentPendingRequests(UUID userId) {
        return delegate.getSentPendingRequests(userId);
    }

    @Override
    public Optional<Friend> find(UUID userId1, UUID userId2) {
        return delegate.find(userId1, userId2);
    }
}
