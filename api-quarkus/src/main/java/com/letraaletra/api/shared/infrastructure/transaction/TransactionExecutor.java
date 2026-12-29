package com.letraaletra.api.shared.infrastructure.transaction;

import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.SystemException;
import jakarta.transaction.UserTransaction;

import java.util.function.Supplier;

/**
 * Port Quarkus (Fase 4) do TransactionExecutor Spring (TransactionTemplate).
 *
 * <p>Semantica identica a do Spring: participa da transacao JTA atual se
 * houver uma (REQUIRED) e comeca uma nova caso contrario; commit no sucesso
 * e rollback em qualquer Throwable que escape da action.
 * {@code TransactionalUseCase}/{@code commit-on-exception} dependem disso.</p>
 */
@ApplicationScoped
public class TransactionExecutor implements TransactionalExecutorService {

    private final UserTransaction userTransaction;

    @Inject
    public TransactionExecutor(UserTransaction userTransaction) {
        this.userTransaction = userTransaction;
    }

    @Override
    public <T> T execute(Supplier<T> action) {
        boolean startedHere = false;
        try {
            if (userTransaction.getStatus() == jakarta.transaction.Status.STATUS_NO_TRANSACTION) {
                userTransaction.begin();
                startedHere = true;
            }
        } catch (SystemException | jakarta.transaction.NotSupportedException e) {
            throw new IllegalStateException("Failed to begin JTA transaction", e);
        }

        try {
            T result = action.get();
            if (startedHere) {
                try {
                    userTransaction.commit();
                } catch (Exception commitEx) {
                    throw new IllegalStateException("Failed to commit JTA transaction", commitEx);
                }
            }
            return result;
        } catch (RuntimeException | Error ex) {
            if (startedHere) {
                rollbackQuietly();
            }
            throw ex;
        }
    }

    private void rollbackQuietly() {
        try {
            userTransaction.rollback();
        } catch (Exception ignored) {
            // nada a fazer: a excecao original ja esta propagada
        }
    }
}
