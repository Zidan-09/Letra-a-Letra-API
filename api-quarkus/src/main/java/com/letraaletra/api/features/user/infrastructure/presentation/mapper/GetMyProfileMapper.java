package com.letraaletra.api.features.user.infrastructure.presentation.mapper;

import com.letraaletra.api.features.user.application.input.GetMyProfileInput;
import com.letraaletra.api.features.user.application.output.GetMyProfileOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.GetMyProfileResponse;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;

import java.util.UUID;

public class GetMyProfileMapper {
    public static GetMyProfileInput toInput(UUID userId) {
        return new GetMyProfileInput(
                userId
        );
    }

    public static GetMyProfileResponse toResponse(GetMyProfileOutput output) {
        return toResponse(output, null);
    }

    public static GetMyProfileResponse toResponse(GetMyProfileOutput output, WsConnectionRegistry connectionRegistry) {
        return new GetMyProfileResponse(
                UserResponseMapper.toResponseWithAccountType(
                        output.user(),
                        output.equipped(),
                        output.accountType() == null ? null : output.accountType().name(),
                        connectionRegistry != null && connectionRegistry.isOnline(output.user().getUserId()))
        );
    }
}
