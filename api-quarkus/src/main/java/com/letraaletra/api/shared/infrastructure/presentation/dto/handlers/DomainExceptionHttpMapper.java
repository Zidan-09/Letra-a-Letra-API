package com.letraaletra.api.shared.infrastructure.presentation.dto.handlers;

import com.letraaletra.api.shared.domain.DomainException;
import com.letraaletra.api.shared.domain.exception.BadGatewayDomainException;
import com.letraaletra.api.shared.domain.exception.BadRequestDomainException;
import com.letraaletra.api.shared.domain.exception.ConflictDomainException;
import com.letraaletra.api.shared.domain.exception.ForbiddenDomainException;
import com.letraaletra.api.shared.domain.exception.NotFoundDomainException;
import com.letraaletra.api.shared.domain.exception.PayloadTooLargeDomainException;
import com.letraaletra.api.shared.domain.exception.TooManyRequestsDomainException;
import com.letraaletra.api.shared.domain.exception.UnauthorizedDomainException;
import jakarta.ws.rs.core.Response.Status;
import org.jboss.logging.Logger;

/**
 * Mapeia a categoria da {@link DomainException} para o status HTTP —
 * mesma tabela do app Spring (`DomainExceptionHttpMapper`).
 */
public final class DomainExceptionHttpMapper {

    private static final Logger LOG = Logger.getLogger(DomainExceptionHttpMapper.class);

    private DomainExceptionHttpMapper() {
    }

    public static Status resolve(DomainException ex) {
        if (ex instanceof NotFoundDomainException) {
            return Status.NOT_FOUND;
        }
        if (ex instanceof ForbiddenDomainException) {
            return Status.FORBIDDEN;
        }
        if (ex instanceof UnauthorizedDomainException) {
            return Status.UNAUTHORIZED;
        }
        if (ex instanceof ConflictDomainException) {
            return Status.CONFLICT;
        }
        if (ex instanceof PayloadTooLargeDomainException) {
            return Status.fromStatusCode(413);
        }
        if (ex instanceof TooManyRequestsDomainException) {
            return Status.TOO_MANY_REQUESTS;
        }
        if (ex instanceof BadGatewayDomainException) {
            return Status.BAD_GATEWAY;
        }
        if (ex instanceof BadRequestDomainException) {
            return Status.BAD_REQUEST;
        }

        LOG.warnf("DomainException without HTTP category mapped to 400: %s", ex.getClass().getName());
        return Status.BAD_REQUEST;
    }
}
