package com.letraaletra.api.shared.infrastructure.websocket;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;

/**
 * Port Quarkus (Fase 4) do AfterCommitRunner Spring.
 *
 * <p>Bean CDI (o {@code TransactionSynchronizationRegistry} do Narayana e
 * um bean): se houver transacao JTA ativa, a acao roda no afterCompletion
 * com status COMMITTED; caso contrario roda imediatamente — mesmo
 * fallback do {@code TransactionSynchronizationManager} do Spring.</p>
 */
@ApplicationScoped
public class AfterCommitRunner {

    private final TransactionSynchronizationRegistry registry;

    @Inject
    public AfterCommitRunner(TransactionSynchronizationRegistry registry) {
        this.registry = registry;
    }

    public void run(Runnable action) {
        if (registry.getTransactionStatus() != Status.STATUS_NO_TRANSACTION) {
            try {
                registry.registerInterposedSynchronization(new Synchronization() {
                    @Override
                    public void beforeCompletion() {
                    }

                    @Override
                    public void afterCompletion(int status) {
                        if (status == Status.STATUS_COMMITTED) {
                            action.run();
                        }
                    }
                });
                return;
            } catch (IllegalStateException ignored) {
                // cai para execucao imediata, como no fallback do Spring
            }
        }
        action.run();
    }
}
