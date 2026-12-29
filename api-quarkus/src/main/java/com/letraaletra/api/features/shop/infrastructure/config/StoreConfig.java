package com.letraaletra.api.features.shop.infrastructure.config;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.features.shop.application.input.BuyOfferInput;
import com.letraaletra.api.features.shop.application.output.BuyOfferOutput;
import com.letraaletra.api.features.shop.application.output.GetActiveOffersOutput;
import com.letraaletra.api.features.shop.application.port.ShopPurchasePort;
import com.letraaletra.api.features.shop.application.usecase.BuyOfferUseCase;
import com.letraaletra.api.features.shop.application.usecase.GetActiveOffersUseCase;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code StoreConfig} Spring (Fase 7, onda 3).
 * Mesmos 2 beans; ofertas ativas recebe {@code null} como o controller Spring.
 */
@ApplicationScoped
public class StoreConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<Void, GetActiveOffersOutput> getActiveOffersUseCase(
            OfferRepository offerRepository
    ) {
        return new TransactionalUseCase<>(
                new GetActiveOffersUseCase(
                        offerRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<BuyOfferInput, BuyOfferOutput> buyOfferUseCase(
            ShopPurchasePort purchasePort,
            OfferRepository offerRepository,
            UserRepository userRepository,
            ItemRepository itemRepository,
            InventoryRepository inventoryRepository,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new BuyOfferUseCase(
                        purchasePort,
                        offerRepository,
                        userRepository,
                        itemRepository,
                        inventoryRepository,
                        auditRecorder
                ),
                transactions
        );
    }
}
