package com.letraaletra.api.features.user.infrastructure.presentation.dto.response;

public record LinkAccountResponse(
        String accountType,
        String email
) {
}
