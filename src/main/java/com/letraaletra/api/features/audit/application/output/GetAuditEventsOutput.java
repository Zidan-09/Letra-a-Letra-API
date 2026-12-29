package com.letraaletra.api.features.audit.application.output;

import com.letraaletra.api.features.audit.domain.AuditEventDetails;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record GetAuditEventsOutput(
        PageResult<AuditEventDetails> events
) {
}
