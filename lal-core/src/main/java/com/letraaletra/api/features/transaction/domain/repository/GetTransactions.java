package com.letraaletra.api.features.transaction.domain.repository;

import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionsPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.UUID;

public interface GetTransactions {
    PageResult<TransactionDetails> get(TransactionsPage page);
    PageResult<TransactionDetails> getByUserId(UUID userId, TransactionsPage page);
}
