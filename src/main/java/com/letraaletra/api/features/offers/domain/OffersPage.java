package com.letraaletra.api.features.offers.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record OffersPage(
        int page,
        int size,
        SortSpec sort
) {
}
