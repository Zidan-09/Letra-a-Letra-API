package com.letraaletra.api.features.offers.application.output;

import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.List;

public record GetOffersOutput(
        PageResult<Offer> offers
) {
}
