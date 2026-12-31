package com.letraaletra.api.features.user.infrastructure.presentation.mapper;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.user.InventoryItemResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.user.UserResponse;

import java.util.List;

public class UserResponseMapper {
    public static UserResponse toResponse(User user, List<InventoryItemResponse> equipped) {
        return new UserResponse(
                user.getUserId(),
                user.getUsername(),
                user.getEmail(),
                user.getAccountType().name(),
                BanInfoResponseMapper.toResponse(user.getBanInfo()),
                user.getStats(),
                equipped == null ? List.of() : List.copyOf(equipped),
                WalletResponseMapper.toResponse(user.getWallet())
        );
    }

    public static UserResponse toResponseWithEquipped(User user, List<com.letraaletra.api.features.user.application.output.EquippedItem> equipped) {
        return toResponse(user, InventoryItemResponseMapper.toResponses(equipped));
    }

    public static UserResponse toResponseWithAccountType(User user, List<com.letraaletra.api.features.user.application.output.EquippedItem> equipped, String accountType) {
        UserResponse response = toResponse(user, InventoryItemResponseMapper.toResponses(equipped));
        return new UserResponse(
                response.userId(),
                response.nickname(),
                response.email(),
                accountType != null ? accountType : user.getAccountType().name(),
                response.banInfo(),
                response.stats(),
                response.equipped(),
                response.wallet()
        );
    }
}
