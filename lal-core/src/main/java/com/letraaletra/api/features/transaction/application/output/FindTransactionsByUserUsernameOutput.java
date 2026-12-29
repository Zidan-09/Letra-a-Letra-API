package com.letraaletra.api.features.transaction.application.output;

import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record FindTransactionsByUserUsernameOutput(
        PageResult<TransactionDetails> transactions
) {
}
