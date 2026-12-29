package com.letraaletra.api.features.admin.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record GetAdminsInput(
        AuthenticatedUser principal,
        int page,
        int size,
        SortSpec sort
) {
}
