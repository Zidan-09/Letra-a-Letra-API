package com.letraaletra.api.features.user.application.output;

import com.letraaletra.api.features.user.domain.AccountType;

public record LinkAccountOutput(
        AccountType accountType,
        String email
) {
}
