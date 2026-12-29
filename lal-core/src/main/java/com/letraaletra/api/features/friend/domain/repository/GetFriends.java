package com.letraaletra.api.features.friend.domain.repository;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendsPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.List;
import java.util.UUID;

public interface GetFriends {
    PageResult<Friend> getFriends(UUID userId, FriendsPage page);
    List<Friend> getPendingRequests(UUID userId);
    List<Friend> getSentPendingRequests(UUID userId);
}
