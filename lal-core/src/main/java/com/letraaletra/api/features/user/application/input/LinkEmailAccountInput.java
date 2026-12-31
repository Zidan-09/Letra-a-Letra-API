package com.letraaletra.api.features.user.application.input;

import java.util.UUID;

public record LinkEmailAccountInput(
        UUID userId,
        String email,
        String password
) {
}
