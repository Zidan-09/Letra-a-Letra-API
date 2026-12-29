package com.letraaletra.api.features.offers.infrastructure.presentation.mapper;

import com.letraaletra.api.features.offers.application.input.GetOffersInput;
import com.letraaletra.api.features.offers.application.output.GetOffersOutput;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.offer.OfferResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;

public class GetOffersMapper {

    public static GetOffersInput toInput(PageQuery.Sanitized pages) {
        return new GetOffersInput(
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<OfferResponse> toResponse(GetOffersOutput output) {
        PageResult<Offer> page = output.offers();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(OfferResponseMapper::toResponse)
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
