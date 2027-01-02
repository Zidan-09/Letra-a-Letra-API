package com.letraaletra.api.features.user.infrastructure.presentation.mapper;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.user.InventoryItemResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.user.UserResponse;

import java.util.List;

public class UserResponseMapper {
    public static UserResponse toResponse(User user, List<InventoryItemResponse> equipped) {
        return toResponse(user, equipped, false);
    }

    public static UserResponse toResponse(User user, List<InventoryItemResponse> equipped, boolean online) {
        return new UserResponse(
                user.getUserId(),
                user.getUsername(),
                user.getEmail(),
                online,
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

    public static UserResponse toResponseWithEquipped(User user, List<com.letraaletra.api.features.user.application.output.EquippedItem> equipped, boolean online) {
        return toResponse(user, InventoryItemResponseMapper.toResponses(equipped), online);
    }

    public static UserResponse toResponseWithAccountType(User user, List<com.letraaletra.api.features.user.application.output.EquippedItem> equipped, String accountType) {
        return toResponseWithAccountType(user, equipped, accountType, false);
    }

    public static UserResponse toResponseWithAccountType(User user, List<com.letraaletra.api.features.user.application.output.EquippedItem> equipped, String accountType, boolean online) {
        UserResponse response = toResponse(user, InventoryItemResponseMapper.toResponses(equipped), online);
        return new UserResponse(
                response.userId(),
                response.nickname(),
                response.email(),
                response.online(),
                accountType != null ? accountType : user.getAccountType().name(),
                response.banInfo(),
                response.stats(),
                response.equipped(),
                response.wallet()
        );
    }
}
