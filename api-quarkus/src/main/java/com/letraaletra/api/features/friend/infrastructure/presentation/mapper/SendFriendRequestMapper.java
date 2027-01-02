package com.letraaletra.api.features.friend.infrastructure.presentation.mapper;

import com.letraaletra.api.features.friend.application.input.SendFriendRequestInput;
import com.letraaletra.api.features.friend.application.output.SendFriendRequestOutput;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.SendFriendRequestResponse;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;

import java.util.UUID;

public class SendFriendRequestMapper {
    public static SendFriendRequestInput toInput(UUID auth, UUID friendId) {
        return new SendFriendRequestInput(
                auth,
                friendId
        );
    }

    public static SendFriendRequestResponse toResponse(SendFriendRequestOutput output) {
        return toResponse(output, null);
    }

    public static SendFriendRequestResponse toResponse(SendFriendRequestOutput output, UUID viewerId) {
        return toResponse(output, viewerId, null);
    }

    public static SendFriendRequestResponse toResponse(SendFriendRequestOutput output, UUID viewerId, WsConnectionRegistry connectionRegistry) {
        return new SendFriendRequestResponse(
                FriendResponseMapper.toResponse(output.friend(), viewerId, output.users(), java.util.Map.of(), connectionRegistry)
        );
    }
}
