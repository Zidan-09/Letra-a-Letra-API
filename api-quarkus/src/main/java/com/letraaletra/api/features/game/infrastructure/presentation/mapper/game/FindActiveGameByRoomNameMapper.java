package com.letraaletra.api.features.game.infrastructure.presentation.mapper.game;

import com.letraaletra.api.features.game.application.input.FindActiveGameByRoomNameInput;
import com.letraaletra.api.features.game.application.output.FindActiveGameByRoomNameOutput;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.game.GameResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;

import java.util.List;
import java.util.Set;

public class FindActiveGameByRoomNameMapper {
    private static final Set<String> ALLOWED_SORTS = Set.of("roomName", "roomCode", "status");

    public static FindActiveGameByRoomNameInput toInput(AuthenticatedUser principal, String roomName, Integer page, Integer size, List<String> sorts) {
        PageQuery.Sanitized sanitized = PageQuery.sanitize(page, size, sorts, ALLOWED_SORTS);

        return new FindActiveGameByRoomNameInput(
                principal,
                roomName,
                sanitized.page(),
                sanitized.size(),
                sanitized.sort()
        );
    }

    public static PageResponse<GameResponse> toResponse(FindActiveGameByRoomNameOutput output) {
        PageResult<Game> page = output.games();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(GameResponseMapper::toResponse)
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
