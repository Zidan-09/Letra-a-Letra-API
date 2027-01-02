package com.letraaletra.api.features.friend.infrastructure.presentation.mapper;

import com.letraaletra.api.features.friend.application.input.GetFriendListInput;
import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.friend.FriendResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;

import java.util.UUID;

public class GetFriendListMapper {
    private static final SortSpec DEFAULT_SORT = SortSpec.by(SortDirection.DESC, "requestDate");

    public static GetFriendListInput toInput(UUID userId, PageQuery.Sanitized pages) {
        SortSpec sort = pages.sort().isSorted() ? pages.sort() : DEFAULT_SORT;

        return new GetFriendListInput(
                userId,
                pages.page(),
                pages.size(),
                sort
        );
    }

    public static PageResponse<FriendResponse> toResponse(GetFriendListOutput output, UUID viewerId) {
        return toResponse(output, viewerId, null);
    }

    public static PageResponse<FriendResponse> toResponse(GetFriendListOutput output, UUID viewerId, WsConnectionRegistry connectionRegistry) {
        PageResult<Friend> page = output.friends();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(friend -> FriendResponseMapper.toResponse(friend, viewerId, output.users(), output.equippedByUser(), connectionRegistry))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
