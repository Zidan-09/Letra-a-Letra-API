package com.letraaletra.api.features.offers.infrastructure.config;

import com.letraaletra.api.features.offers.application.input.DeleteOfferInput;
import com.letraaletra.api.features.offers.application.input.DisableOfferInput;
import com.letraaletra.api.features.offers.application.input.EnableOfferInput;
import com.letraaletra.api.features.offers.application.input.FindOfferInput;
import com.letraaletra.api.features.offers.application.input.GetOffersInput;
import com.letraaletra.api.features.offers.application.input.RegisterOfferInput;
import com.letraaletra.api.features.offers.application.output.DeleteOfferOutput;
import com.letraaletra.api.features.offers.application.output.DisableOfferOutput;
import com.letraaletra.api.features.offers.application.output.EnableOfferOutput;
import com.letraaletra.api.features.offers.application.output.FindOfferOutput;
import com.letraaletra.api.features.offers.application.output.GetOffersOutput;
import com.letraaletra.api.features.offers.application.output.RegisterOfferOutput;
import com.letraaletra.api.features.offers.application.usecase.DeleteOfferUseCase;
import com.letraaletra.api.features.offers.application.usecase.DisableOfferUseCase;
import com.letraaletra.api.features.offers.application.usecase.EnableOfferUseCase;
import com.letraaletra.api.features.offers.application.usecase.FindOfferUseCase;
import com.letraaletra.api.features.offers.application.usecase.GetOffersUseCase;
import com.letraaletra.api.features.offers.application.usecase.RegisterOfferUseCase;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.features.reward.application.port.RewardFactory;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code OffersConfig} Spring (Fase 7, onda 3).
 * Mesmos 6 beans, mesmas dependências.
 */
@ApplicationScoped
public class OffersConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<RegisterOfferInput, RegisterOfferOutput> registerOfferUseCase(
            OfferRepository offerRepository,
            AdminChecker adminChecker,
            RewardFactory rewardFactory
    ) {
        return new TransactionalUseCase<>(
                new RegisterOfferUseCase(
                        offerRepository,
                        adminChecker,
                        rewardFactory
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<EnableOfferInput, EnableOfferOutput> enableOfferUseCase(
            OfferRepository offerRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new EnableOfferUseCase(
                        offerRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DisableOfferInput, DisableOfferOutput> disableOfferUseCase(
            OfferRepository offerRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new DisableOfferUseCase(
                        offerRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindOfferInput, FindOfferOutput> findOfferUseCase(
            OfferRepository offerRepository
    ) {
        return new TransactionalUseCase<>(
                new FindOfferUseCase(
                        offerRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetOffersInput, GetOffersOutput> getOffersUseCase(
            OfferRepository offerRepository
    ) {
        return new TransactionalUseCase<>(
                new GetOffersUseCase(
                        offerRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DeleteOfferInput, DeleteOfferOutput> deleteOfferUseCase(
            OfferRepository offerRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new DeleteOfferUseCase(
                        offerRepository,
                        adminChecker
                ),
                transactions
        );
    }
}
