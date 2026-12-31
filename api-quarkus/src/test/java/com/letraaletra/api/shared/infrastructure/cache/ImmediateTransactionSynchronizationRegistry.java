package com.letraaletra.api.shared.infrastructure.cache;

import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry fake: sem transacao ativa, o AfterCommitRunner executa a acao
 * imediatamente (fallback documentado), o que basta para os testes dos
 * decoradores de cache.
 */
public class ImmediateTransactionSynchronizationRegistry implements TransactionSynchronizationRegistry {

    private final List<Synchronization> registered = new CopyOnWriteArrayList<>();

    @Override
    public Object getTransactionKey() {
        return null;
    }

    @Override
    public void putResource(Object key, Object value) {
    }

    @Override
    public Object getResource(Object key) {
        return null;
    }

    @Override
    public void registerInterposedSynchronization(Synchronization sync) {
        registered.add(sync);
    }

    @Override
    public int getTransactionStatus() {
        return jakarta.transaction.Status.STATUS_NO_TRANSACTION;
    }

    @Override
    public void setRollbackOnly() {
    }

    @Override
    public boolean getRollbackOnly() {
        return false;
    }
}
