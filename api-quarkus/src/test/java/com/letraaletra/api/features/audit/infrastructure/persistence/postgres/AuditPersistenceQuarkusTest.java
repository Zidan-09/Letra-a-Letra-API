package com.letraaletra.api.features.audit.infrastructure.persistence.postgres;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditActorType;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventFilter;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditOutcome;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.features.audit.infrastructure.persistence.postgres.adapter.JpaAuditEventRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.features.audit.domain.AuditEventDetails;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.SystemException;
import jakarta.transaction.UserTransaction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fase 4: JPQL dinamico (Tuple) + REQUIRES_NEW do audit recorder.
 * A auditoria de FALHA deve sobreviver ao rollback da transacao de negocio.
 */
@QuarkusTest
@DisplayName("Audit persistence (Quarkus/Postgres)")
class AuditPersistenceQuarkusTest {

    @Inject
    JpaAuditEventRepository repository;

    @Inject
    BusinessAuditRecorder recorder;

    @Inject
    UserTransaction userTransaction;

    private AuditEvent newEvent(UUID eventId, AuditOutcome outcome, UUID transactionId) {
        return AuditEvent.builder()
                .eventId(eventId)
                .occurredAt(Instant.now())
                .category(AuditCategory.ACCOUNT)
                .eventType(AuditEventType.COMMAND_FAILED)
                .outcome(outcome)
                .actor(new AuditActor(AuditActorType.USER, UUID.randomUUID(), "tester"))
                .resourceType(AuditResourceType.USER)
                .resourceId("user-1")
                .sourceType(AuditSourceType.SYSTEM)
                .transactionId(transactionId)
                .metadata(Map.of("source", "fase4-test"))
                .build();
    }

    @Test
    @DisplayName("save + find com filtro dinamico (JPQL StringBuilder/Tuple)")
    void saveAndFind_ShouldFilterDynamically() {
        UUID txId = UUID.randomUUID();
        repository.save(newEvent(UUID.randomUUID(), AuditOutcome.SUCCESS, txId));

        assertTrue(repository.existsByTransactionId(txId));

        AuditEventFilter filter = new AuditEventFilter(
                null, null, AuditEventType.COMMAND_FAILED, AuditCategory.ACCOUNT,
                null, null, null, null, null, null, null, null, txId);
        PageResult<AuditEventDetails> page = repository.find(filter, 0, 10, true);
        assertEquals(1, page.getTotalElements());
        assertEquals(txId, page.getContent().getFirst().transactionId());
    }

    @Test
    @DisplayName("recordFailure (REQUIRES_NEW) sobrevive ao rollback da transacao de negocio")
    void recordFailure_ShouldSurviveBusinessRollback() throws Exception {
        UUID txId = UUID.randomUUID();
        AuditEvent failure = newEvent(UUID.randomUUID(), AuditOutcome.SUCCESS, txId);

        userTransaction.begin();
        try {
            recorder.recordFailure(failure);
            userTransaction.rollback();
        } catch (Exception ex) {
            userTransaction.rollback();
            throw ex;
        }
        assertEquals(Status.STATUS_NO_TRANSACTION, userTransaction.getStatus());
        // A auditoria de falha comitou em transacao propria (REQUIRES_NEW).
        assertTrue(repository.existsByTransactionId(txId),
                "registro de FALHA deveria existir apos rollback da transacao de negocio");
    }
}
