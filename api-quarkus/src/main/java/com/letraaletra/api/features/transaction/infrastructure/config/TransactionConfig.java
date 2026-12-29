package com.letraaletra.api.features.transaction.infrastructure.config;

import com.letraaletra.api.features.transaction.application.input.FindTransactionInput;
import com.letraaletra.api.features.transaction.application.input.FindTransactionsByUserInput;
import com.letraaletra.api.features.transaction.application.input.FindTransactionsByUserUsernameInput;
import com.letraaletra.api.features.transaction.application.input.GetTransactionsInput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionOutput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionsByUserOutput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionsByUserUsernameOutput;
import com.letraaletra.api.features.transaction.application.output.GetTransactionsOutput;
import com.letraaletra.api.features.transaction.application.usecase.FindTransactionByUserUseCase;
import com.letraaletra.api.features.transaction.application.usecase.FindTransactionUseCase;
import com.letraaletra.api.features.transaction.application.usecase.FindTransactionsByUserUsernameUseCase;
import com.letraaletra.api.features.transaction.application.usecase.GetTransactionsUseCase;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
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

    @Produces
    @ApplicationScoped
    public UseCase<FindTransactionInput, FindTransactionOutput> findTransactionUseCase(
            TransactionRepository transactionRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new FindTransactionUseCase(
                        transactionRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindTransactionsByUserInput, FindTransactionsByUserOutput> findTransactionByUserUseCase(
            TransactionRepository transactionRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new FindTransactionByUserUseCase(
                        transactionRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindTransactionsByUserUsernameInput, FindTransactionsByUserUsernameOutput> findTransactionsByUserNicknameUseCase(
            UserRepository userRepository,
            TransactionRepository transactionRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new FindTransactionsByUserUsernameUseCase(
                        userRepository,
                        transactionRepository,
                        adminChecker
                ),
                transactions
        );
    }
}
