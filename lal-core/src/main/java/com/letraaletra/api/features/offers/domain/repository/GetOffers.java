package com.letraaletra.api.features.offers.domain.repository;

import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.List;

public interface GetOffers {
    PageResult<Offer> get(OffersPage page);
    List<Offer> getActiveOffers();
}
