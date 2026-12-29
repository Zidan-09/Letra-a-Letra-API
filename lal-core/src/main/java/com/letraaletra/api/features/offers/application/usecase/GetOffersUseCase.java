package com.letraaletra.api.features.offers.application.usecase;

import com.letraaletra.api.features.offers.application.input.GetOffersInput;
import com.letraaletra.api.features.offers.application.output.GetOffersOutput;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public class GetOffersUseCase implements UseCase<GetOffersInput, GetOffersOutput> {
    private final OfferRepository offerRepository;

    public GetOffersUseCase(
            OfferRepository offerRepository
    ) {
        this.offerRepository = offerRepository;
    }

    @Override
    public GetOffersOutput execute(GetOffersInput input) {
        PageResult<Offer> offers = offerRepository.get(
                new OffersPage(
                        input.page(),
                        input.size(),
                        input.sort()
                )
        );

        return new GetOffersOutput(offers);
    }
}
