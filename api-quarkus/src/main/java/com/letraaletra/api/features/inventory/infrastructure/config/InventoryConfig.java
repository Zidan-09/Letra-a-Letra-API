package com.letraaletra.api.features.inventory.infrastructure.config;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.inventory.application.input.ConsumeItemInput;
import com.letraaletra.api.features.inventory.application.input.EquipItemInput;
import com.letraaletra.api.features.inventory.application.input.GetInventoryInput;
import com.letraaletra.api.features.inventory.application.input.GetUserItemsInput;
import com.letraaletra.api.features.inventory.application.input.GrantItemInput;
import com.letraaletra.api.features.inventory.application.input.RevokeItemInput;
import com.letraaletra.api.features.inventory.application.output.ConsumeItemOutput;
import com.letraaletra.api.features.inventory.application.output.EquipItemOutput;
import com.letraaletra.api.features.inventory.application.output.GetInventoryOutput;
import com.letraaletra.api.features.inventory.application.output.GetUserItemsOutput;
import com.letraaletra.api.features.inventory.application.output.GrantItemOutput;
import com.letraaletra.api.features.inventory.application.output.RevokeItemOutput;
import com.letraaletra.api.features.inventory.application.usecase.ConsumeItemUseCase;
import com.letraaletra.api.features.inventory.application.usecase.EquipItemUseCase;
import com.letraaletra.api.features.inventory.application.usecase.GetInventoryUseCase;
import com.letraaletra.api.features.inventory.application.usecase.GetUserItemsUseCase;
import com.letraaletra.api.features.inventory.application.usecase.GrantItemUseCase;
import com.letraaletra.api.features.inventory.application.usecase.RevokeItemUseCase;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.items.domain.repository.ItemLookup;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.inventory.infrastructure.cache.CachedGetUserItemsUseCase;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import io.quarkus.security.identity.SecurityIdentity;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code InventoryConfig} Spring (Fase 7, onda 3).
 * Mesmos 6 beans (inclui {@code getInventoryUseCase}/{@code grantItemUseCase} sem
 * controller, usados pelas ondas 4/5).
 */
@ApplicationScoped
public class InventoryConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Inject
    @Any
    Instance<SecurityIdentity> securityIdentity;

    @Produces
    @ApplicationScoped
    public UseCase<GetInventoryInput, GetInventoryOutput> getInventoryUseCase(
            InventoryRepository inventoryRepository
    ) {
        return new TransactionalUseCase<>(
                new GetInventoryUseCase(
                        inventoryRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetUserItemsInput, GetUserItemsOutput> getUserItemsUseCase(
            InventoryRepository inventoryRepository,
            ItemLookup itemLookup,
            CachePort cache
    ) {
        return new CachedGetUserItemsUseCase(
                new TransactionalUseCase<>(
                        new GetUserItemsUseCase(
                                inventoryRepository,
                                itemLookup
                        ),
                        transactions
                ),
                cache,
                () -> {
                    try {
                        // SecurityIdentity nao e bean CDI @Default injetavel
                        // (proveniente de request via produtor qualificado):
                        // resolve lazy via Instance @Any e fail-safe para null.
                        SecurityIdentity identity = securityIdentity == null || securityIdentity.isUnsatisfied()
                                ? null
                                : securityIdentity.get();
                        if (identity == null || identity.isAnonymous()) {
                            return null;
                        }
                        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current();
                        if (principal != null) {
                            return principal.auth();
                        }
                        // JwtPrincipalIdentity e package-private: o UUID so chega
                        // via getPrincipal(Class) quando o cast casa; o nome
                        // (getPrincipal().getName()) e o username, nao o id.
                        // Cast raw: AuthenticatedUser nao estende Principal,
                        // mas o isInstance dentro de JwtPrincipalIdentity resolve.
                        @SuppressWarnings({"rawtypes", "unchecked"})
                        Object fromIdentity = identity.getPrincipal((Class) AuthenticatedUser.class);
                        return fromIdentity instanceof AuthenticatedUser authenticated
                                ? authenticated.auth()
                                : null;
                    } catch (RuntimeException ex) {
                        return null;
                    }
                }
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GrantItemInput, GrantItemOutput> grantItemUseCase(
            ItemLookup itemLookup,
            InventoryRepository inventoryRepository,
            AdminChecker adminChecker,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new GrantItemUseCase(
                        itemLookup,
                        inventoryRepository,
                        adminChecker,
                        auditRecorder
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ConsumeItemInput, ConsumeItemOutput> consumeItemUseCase(
            ItemLookup itemLookup,
            InventoryRepository inventoryRepository,
            UserRepository userRepository,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new ConsumeItemUseCase(
                        itemLookup,
                        inventoryRepository,
                        userRepository,
                        auditRecorder
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<EquipItemInput, EquipItemOutput> equipItemUseCase(
            ItemLookup ItemLookup,
            InventoryRepository inventoryRepository,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new EquipItemUseCase(
                        ItemLookup,
                        inventoryRepository,
                        auditRecorder
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RevokeItemInput, RevokeItemOutput> revokeItemUseCase(
            ItemLookup ItemLookup,
            InventoryRepository inventoryRepository,
            AdminChecker adminChecker,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new RevokeItemUseCase(
                        ItemLookup,
                        inventoryRepository,
                        adminChecker,
                        auditRecorder
                ),
                transactions
        );
    }
}
