package com.letraaletra.api.features.user.infrastructure.presentation.mapper;

import com.letraaletra.api.features.user.application.input.GetUsersInput;
import com.letraaletra.api.features.user.application.output.EquippedItem;
import com.letraaletra.api.features.user.application.output.GetUsersOutput;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.user.UserResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class GetUsersMapper {
    private static final Set<String> ALLOWED_SORTS = Set.of("username", "email", "createdAt");

    public static GetUsersInput toInput(AuthenticatedUser principal, PageQuery.Sanitized pages) {
        return new GetUsersInput(
                principal,
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<UserResponse> toResponse(GetUsersOutput output) {
        return toResponse(output, null);
    }

    public static PageResponse<UserResponse> toResponse(GetUsersOutput output, WsConnectionRegistry connectionRegistry) {
        PageResult<User> page = output.users();
        Map<UUID, List<EquippedItem>> equippedByUser = output.equippedByUser();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(user -> UserResponseMapper.toResponseWithEquipped(user, equippedByUser == null ? List.of() : equippedByUser.getOrDefault(user.getUserId(), List.of()), connectionRegistry != null && connectionRegistry.isOnline(user.getUserId())))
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
