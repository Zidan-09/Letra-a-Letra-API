package com.letraaletra.api.features.friend.infrastructure.presentation.mapper;

import com.letraaletra.api.features.friend.application.input.GetFriendListInput;
import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.friend.FriendResponse;
import com.letraaletra.api.shared.infrastructure.presentation.Pageables;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.presentation.SpringPaginationMapper;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.UUID;

public class GetFriendListMapper {
    private static final Set<String> ALLOWED_SORTS = Set.of("requestDate", "status");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "requestDate");

    public static GetFriendListInput toInput(UUID userId, Pageable pageable) {
        Pageable pages = Pageables.sanitize(pageable, ALLOWED_SORTS, DEFAULT_SORT);

        return new GetFriendListInput(
                userId,
                pages.getPageNumber(),
                pages.getPageSize(),
                SpringPaginationMapper.fromSpringSort(pages.getSort())
        );
    }

    public static PageResponse<FriendResponse> toResponse(GetFriendListOutput output, UUID viewerId) {
        PageResult<Friend> page = output.friends();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(friend -> FriendResponseMapper.toResponse(friend, viewerId, output.users(), output.equippedByUser()))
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
