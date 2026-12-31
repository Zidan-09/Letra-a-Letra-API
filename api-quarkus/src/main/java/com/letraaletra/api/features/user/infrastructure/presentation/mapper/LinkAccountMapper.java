package com.letraaletra.api.features.user.infrastructure.presentation.mapper;

import com.letraaletra.api.features.user.application.input.CreateGuestUserInput;
import com.letraaletra.api.features.user.application.input.LinkEmailAccountInput;
import com.letraaletra.api.features.user.application.input.LinkGoogleAccountInput;
import com.letraaletra.api.features.user.application.output.LinkAccountOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.LinkEmailAccountRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.LinkGoogleAccountRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.LinkAccountResponse;

import java.util.UUID;

public class LinkAccountMapper {

    public static CreateGuestUserInput toCreateGuestInput() {
        return new CreateGuestUserInput();
    }

    public static LinkEmailAccountInput toLinkEmailInput(UUID userId, LinkEmailAccountRequest request) {
        return new LinkEmailAccountInput(userId, EmailNormalizer.normalize(request.email()), request.password());
    }

    public static LinkGoogleAccountInput toLinkGoogleInput(UUID userId, LinkGoogleAccountRequest request) {
        return new LinkGoogleAccountInput(userId, request.token());
    }

    public static LinkAccountResponse toResponse(LinkAccountOutput output) {
        return new LinkAccountResponse(output.accountType().name(), output.email());
    }
}
