package com.letraaletra.api.features.transaction.infrastructure.cache;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.transaction.domain.OperationType;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionReason;

import java.time.LocalDateTime;
import java.util.UUID;

/** Snapshot serializavel de {@link TransactionDetails} (REDIS_CACHE_PLAN.md Fase 5). */
public record TransactionSnapshot(
        UUID transactionId,
        UUID userId,
        String username,
        CoinType coinType,
        long amount,
        long balanceBefore,
        long balanceAfter,
        OperationType operation,
        TransactionReason reason,
        UUID referenceId,
        String referenceType,
        String referenceName,
        LocalDateTime transactionDate
) {

    public static TransactionSnapshot fromDomain(TransactionDetails details) {
        return new TransactionSnapshot(
                details.transactionId(),
                details.userId(),
                details.username(),
                details.coinType(),
                details.amount(),
                details.balanceBefore(),
                details.balanceAfter(),
                details.operation(),
                details.reason(),
                details.referenceId(),
                details.referenceType(),
                details.referenceName(),
                details.transactionDate());
    }

    public TransactionDetails toDomain() {
        return new TransactionDetails(
                transactionId,
                userId,
                username,
                coinType,
                amount,
                balanceBefore,
                balanceAfter,
                operation,
                reason,
                referenceId,
                referenceType,
                referenceName,
                transactionDate);
    }
}
