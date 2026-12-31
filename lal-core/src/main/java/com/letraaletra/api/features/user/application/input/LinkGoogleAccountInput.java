package com.letraaletra.api.features.user.application.input;

import java.util.UUID;

public record LinkGoogleAccountInput(
        UUID userId,
        String token
) {
}
