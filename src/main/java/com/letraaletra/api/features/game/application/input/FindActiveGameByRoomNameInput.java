package com.letraaletra.api.features.game.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record FindActiveGameByRoomNameInput(
        AuthenticatedUser principal,
        String roomName,
        int page,
        int size,
        SortSpec sort
) {
}
