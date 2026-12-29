package com.letraaletra.api.features.transaction.infrastructure.presentation.mapper;

import com.letraaletra.api.features.transaction.application.input.FindTransactionsByUserInput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionsByUserOutput;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.infrastructure.presentation.dto.response.transaction.TransactionResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.UUID;

public class FindTransactionsByUserMapper {

    public static FindTransactionsByUserInput toInput(AuthenticatedUser principal, UUID userId, PageQuery.Sanitized pages) {
        return new FindTransactionsByUserInput(
                principal,
                userId,
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<TransactionResponse> toResponse(FindTransactionsByUserOutput output) {
        PageResult<TransactionDetails> page = output.transactions();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(TransactionResponseMapper::toResponse)
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
