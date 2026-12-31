package com.letraaletra.api.features.transaction.infrastructure.cache;

import com.letraaletra.api.features.user.application.output.GetMyTransactionsOutput;
import com.letraaletra.api.shared.infrastructure.cache.PageSnapshot;

/** Snapshot serializavel do extrato proprio (REDIS_CACHE_PLAN.md Fase 5). */
public record MyTransactionsSnapshot(
        PageSnapshot<TransactionSnapshot> transactions
) {

    public static MyTransactionsSnapshot fromOutput(GetMyTransactionsOutput output) {
        return new MyTransactionsSnapshot(
                PageSnapshot.fromPage(output.transactions().map(TransactionSnapshot::fromDomain)));
    }

    public GetMyTransactionsOutput toOutput() {
        return new GetMyTransactionsOutput(transactions.toPageResult(TransactionSnapshot::toDomain));
    }
}
