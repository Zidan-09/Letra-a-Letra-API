package com.letraaletra.api.features.audit.infrastructure.service;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditOutcome;
import com.letraaletra.api.features.audit.domain.repository.SaveAuditEvent;
import com.letraaletra.api.shared.application.port.OperationContext;
import com.letraaletra.api.shared.infrastructure.audit.MdcOperationContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.SystemException;
import jakarta.transaction.Transaction;
import jakarta.transaction.TransactionManager;
import jakarta.transaction.UserTransaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.transaction.xa.XAResource;

/**
 * Port Quarkus (opcao B) de {@code PersistedAuditRecorder} (Spring).
 * {@code PROPAGATION_REQUIRES_NEW} do {@code TransactionTemplate} Spring
 * vira suspend/begin/commit/resume explicito no Narayana — mesma
 * semantica: a auditoria de FALHA sobrevive ao rollback da transacao
 * de negocio em curso.
 */
@ApplicationScoped
public class PersistedAuditRecorder implements BusinessAuditRecorder {

    private static final Logger logger = LoggerFactory.getLogger(PersistedAuditRecorder.class);
    private static final String SOURCE_DETAIL_MDC_KEY = MdcOperationContext.SOURCE_DETAIL_KEY;

    private final SaveAuditEvent saveAuditEvent;
    private final OperationContext operationContext;
    private final TransactionManager transactionManager;
    private final UserTransaction userTransaction;

    @Inject
    public PersistedAuditRecorder(
            SaveAuditEvent saveAuditEvent,
            OperationContext operationContext,
            TransactionManager transactionManager,
            UserTransaction userTransaction
    ) {
        this.saveAuditEvent = saveAuditEvent;
        this.operationContext = operationContext;
        this.transactionManager = transactionManager;
        this.userTransaction = userTransaction;
    }

    @Override
    public void record(AuditEvent event) {
        saveAuditEvent.save(enrich(event));
    }

    @Override
    public void recordFailure(AuditEvent event) {
        AuditEvent failureEvent = enrich(event.toBuilder().outcome(AuditOutcome.FAILURE).build());

        Transaction suspended = null;
        try {
            if (transactionManager.getStatus() != Status.STATUS_NO_TRANSACTION) {
                suspended = transactionManager.suspend();
            }
            userTransaction.begin();
            try {
                saveAuditEvent.save(failureEvent);
                userTransaction.commit();
            } catch (Exception ex) {
                try {
                    userTransaction.rollback();
                } catch (Exception ignored) {
                    // rollback silencioso; o log abaixo registra a falha
                }
                throw ex;
            }
        } catch (Exception ex) {
            logger.error(
                    "Failed to persist FAILURE audit event {} (resource={}/{})",
                    failureEvent.eventType(),
                    failureEvent.resourceType(),
                    failureEvent.resourceId(),
                    ex
            );
        } finally {
            if (suspended != null) {
                try {
                    transactionManager.resume(suspended);
                } catch (SystemException | jakarta.transaction.InvalidTransactionException ignored) {
                    // retomada falhou; nada mais a fazer neste caminho de erro
                }
            }
        }
    }

    private AuditEvent enrich(AuditEvent event) {
        String mdcSourceDetail = org.slf4j.MDC.get(SOURCE_DETAIL_MDC_KEY);

        return event.toBuilder()
                .requestId(event.requestId() == null
                        ? operationContext.currentRequestId().orElse(null)
                        : event.requestId())
                .operationId(event.operationId() == null
                        ? operationContext.currentOperationId().orElse(null)
                        : event.operationId())
                .correlationId(event.correlationId() == null
                        ? operationContext.currentCorrelationId().orElse(null)
                        : event.correlationId())
                .sourceDetail(event.sourceDetail() == null ? mdcSourceDetail : event.sourceDetail())
                .build();
    }
}
