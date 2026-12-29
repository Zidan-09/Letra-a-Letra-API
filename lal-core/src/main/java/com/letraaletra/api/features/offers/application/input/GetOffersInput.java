package com.letraaletra.api.features.offers.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record GetOffersInput(
        int page,
        int size,
        SortSpec sort
) {
}
