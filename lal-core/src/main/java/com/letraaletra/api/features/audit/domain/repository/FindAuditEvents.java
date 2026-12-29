package com.letraaletra.api.features.audit.domain.repository;

import com.letraaletra.api.features.audit.domain.AuditEventDetails;
import com.letraaletra.api.features.audit.domain.AuditEventFilter;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.UUID;

public interface FindAuditEvents {
    PageResult<AuditEventDetails> find(AuditEventFilter filter, int page, int size, boolean ascending);

    boolean existsByTransactionId(UUID transactionId);
}
