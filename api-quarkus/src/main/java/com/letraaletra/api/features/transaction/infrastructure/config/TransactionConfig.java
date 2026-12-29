package com.letraaletra.api.features.transaction.infrastructure.config;

import com.letraaletra.api.features.transaction.application.input.GetTransactionsInput;
import com.letraaletra.api.features.transaction.application.output.GetTransactionsOutput;
import com.letraaletra.api.features.transaction.application.usecase.GetTransactionsUseCase;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do bean Spring
 * {@code getTransactionsUseCase}, definido originalmente no
 * {@code UserConfig} (feature transaction, onda 2).
 */
@ApplicationScoped
public class TransactionConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<GetTransactionsInput, GetTransactionsOutput> getTransactionsUseCase(
            TransactionRepository transactionRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetTransactionsUseCase(transactionRepository, adminChecker),
                transactions
        );
    }
}
