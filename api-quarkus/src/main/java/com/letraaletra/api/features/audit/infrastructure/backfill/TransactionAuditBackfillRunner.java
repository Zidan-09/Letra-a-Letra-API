package com.letraaletra.api.features.audit.infrastructure.backfill;

import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditActorType;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.features.audit.domain.repository.FindAuditEvents;
import com.letraaletra.api.features.audit.domain.repository.SaveAuditEvent;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionReason;
import com.letraaletra.api.features.transaction.domain.TransactionsPage;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

/**
 * Port Quarkus do backfill Spring (@ConditionalOnProperty audit.backfill.enabled=true
 * + CommandLineRunner @Transactional): roda no StartupEvent apenas quando
 * {@code app.audit.backfill.enabled=true}.
 */
@ApplicationScoped
public class TransactionAuditBackfillRunner {

    private static final Logger logger = Logger.getLogger(TransactionAuditBackfillRunner.class);
    private static final String SOURCE_DETAIL = "TRANSACTION_BACKFILL";
    private static final int PAGE_SIZE = 500;

    @ConfigProperty(name = "app.audit.backfill.enabled", defaultValue = "false")
    boolean enabled;

    @Inject
    TransactionRepository transactionRepository;

    @Inject
    SaveAuditEvent saveAuditEvent;

    @Inject
    FindAuditEvents existenceChecker;

    @Transactional
    void onStart(@Observes StartupEvent event) {
        if (!enabled) {
            return;
        }

        logger.info("Audit backfill started");

        int page = 0;
        long migrated = 0;
        PageResult<TransactionDetails> transactions;

        do {
            transactions = transactionRepository.get(new TransactionsPage(page, PAGE_SIZE, SortSpec.by(SortDirection.ASC, "createdAt")));

            for (TransactionDetails transaction : transactions.getContent()) {
                if (existenceChecker.existsByTransactionId(transaction.transactionId())) {
                    continue;
                }

                saveAuditEvent.save(toAuditEvent(transaction));
                migrated++;
            }

            page++;
        } while (page < transactions.getTotalPages());

        logger.infof("Audit backfill finished: %s events created", migrated);
    }

    private AuditEvent toAuditEvent(TransactionDetails transaction) {
        UUID userId = transaction.userId();

        return AuditEvent.builder()
                .eventId(UUID.randomUUID())
                .occurredAt(transaction.transactionDate().atZone(ZoneId.systemDefault()).toInstant())
                .category(AuditCategory.ECONOMY)
                .eventType(resolveEventType(transaction))
                .actor(resolveActor(transaction))
                .targetUserId(userId)
                .resourceType(AuditResourceType.WALLET)
                .resourceId(userId != null ? userId.toString() : "unknown")
                .beforeState(Map.of(coinKey(transaction), (long) transaction.balanceBefore()))
                .afterState(Map.of(coinKey(transaction), (long) transaction.balanceAfter()))
                .delta(Map.of(coinKey(transaction), resolveSignedAmount(transaction)))
                .reasonCode(transaction.reason() != null ? transaction.reason().name() : null)
                .sourceType(AuditSourceType.SYSTEM)
                .sourceDetail(SOURCE_DETAIL)
                .transactionId(transaction.transactionId())
                .metadata(Map.of("source", "MIGRATION"))
                .build();
    }

    private String coinKey(TransactionDetails transaction) {
        return transaction.coinType() != null ? transaction.coinType().name() : "UNKNOWN";
    }

    private AuditEventType resolveEventType(TransactionDetails transaction) {
        if (transaction.operation() == null) {
            return AuditEventType.WALLET_CREDITED;
        }

        return transaction.operation().name().equals("CREDIT")
                ? AuditEventType.WALLET_CREDITED
                : AuditEventType.WALLET_DEBITED;
    }

    private long resolveSignedAmount(TransactionDetails transaction) {
        boolean credit = transaction.operation() == null
                || transaction.operation().name().equals("CREDIT");

        return credit ? transaction.amount() : -transaction.amount();
    }

    private AuditActor resolveActor(TransactionDetails transaction) {
        TransactionReason reason = transaction.reason();

        if (reason == TransactionReason.ADMIN_GIVE || reason == TransactionReason.ADMIN_REVOKE) {
            return new AuditActor(AuditActorType.ADMIN, transaction.referenceId(), transaction.referenceName());
        }

        if (reason == TransactionReason.LEVEL_UP) {
            return AuditActor.system();
        }

        return new AuditActor(AuditActorType.USER, transaction.userId(), transaction.username());
    }
}
