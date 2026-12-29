package com.letraaletra.api.features.user.application.output;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record FindUserByUsernameOutput(
        PageResult<User> users,
        Map<UUID, List<EquippedItem>> equippedByUser
) {
}
