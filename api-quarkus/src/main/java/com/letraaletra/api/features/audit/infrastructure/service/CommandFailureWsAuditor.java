package com.letraaletra.api.features.audit.infrastructure.service;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditActorType;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.shared.infrastructure.websocket.WsCommandFailureAuditor;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;
import java.util.UUID;

/** Port Quarkus (Fase 7, onda 5) do {@code CommandFailureWsAuditor} Spring. */
@ApplicationScoped
public class CommandFailureWsAuditor implements WsCommandFailureAuditor {

    @Inject
    BusinessAuditRecorder auditRecorder;

    @Override
    public void recordCommandFailure(WsSessionContext session, String gameId, Throwable rootCause) {
        try {
            AuditResourceType resourceType = gameId != null
                    ? AuditResourceType.ROOM
                    : AuditResourceType.USER;

            String resourceId = gameId != null
                    ? gameId
                    : session.getUserId() == null ? "anonymous" : session.getUserId();

            auditRecorder.recordFailure(AuditEvent.builder()
                    .category(AuditCategory.OPERATION)
                    .eventType(AuditEventType.COMMAND_FAILED)
                    .actor(sessionActor(session))
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .failureReason(rootCause.getMessage())
                    .sourceType(AuditSourceType.WEBSOCKET)
                    .metadata(Map.of("exceptionType", rootCause.getClass().getSimpleName()))
                    .build());
        } catch (Exception ignored) {
            // FAILURE recording is best-effort; never masks the original error.
        }
    }

    private AuditActor sessionActor(WsSessionContext session) {
        String userIdAttr = session.getUserId();

        if (userIdAttr == null) {
            return new AuditActor(AuditActorType.SYSTEM, null, "ANONYMOUS");
        }

        try {
            return new AuditActor(AuditActorType.USER, UUID.fromString(userIdAttr), null);
        } catch (IllegalArgumentException ignored) {
            return new AuditActor(AuditActorType.SYSTEM, null, "ANONYMOUS");
        }
    }
}
