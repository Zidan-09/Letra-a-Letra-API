package com.letraaletra.api.features.offers.infrastructure.scheduler;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import com.letraaletra.api.shared.application.port.OperationContext;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Port Quarkus do {@code OfferExpirationScheduler} Spring
 * ({@code @Scheduled(fixedRate=60000)} -> {@code @Scheduled(every="60s")}).
 */
@ApplicationScoped
public class OfferExpirationScheduler {

    private static final String SOURCE_DETAIL = "OFFER_EXPIRATION_SCHEDULER";

    @Inject
    OfferRepository offerRepository;

    @Inject
    BusinessAuditRecorder auditRecorder;

    @Inject
    OperationContext operationContext;

    @Scheduled(every = "60s")
    @Transactional
    public void expireOffers() {
        List<UUID> expiredIds = offerRepository.findActiveExpiredIds();

        if (expiredIds.isEmpty()) {
            return;
        }

        operationContext.runAsOperation(UUID.randomUUID(), null, () -> {
            offerRepository.expireOffers();

            expiredIds.forEach(offerId -> auditRecorder.record(AuditEvent.builder()
                    .category(AuditCategory.ADMINISTRATION)
                    .eventType(AuditEventType.CATALOG_CHANGED)
                    .actor(AuditActor.system())
                    .resourceType(AuditResourceType.OFFER)
                    .resourceId(offerId.toString())
                    .reasonCode("EXPIRED")
                    .sourceType(AuditSourceType.SCHEDULER)
                    .sourceDetail(SOURCE_DETAIL)
                    .delta(Map.of("active", false))
                    .build()));
        });
    }
}
