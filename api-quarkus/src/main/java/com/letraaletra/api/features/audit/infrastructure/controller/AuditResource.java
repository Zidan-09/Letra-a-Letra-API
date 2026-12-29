package com.letraaletra.api.features.audit.infrastructure.controller;

import com.letraaletra.api.features.audit.application.input.GetAuditEventsInput;
import com.letraaletra.api.features.audit.application.input.GetResourceAuditHistoryInput;
import com.letraaletra.api.features.audit.application.input.GetUserAuditHistoryInput;
import com.letraaletra.api.features.audit.application.output.GetAuditEventsOutput;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditOutcome;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.infrastructure.presentation.dto.response.AuditEventResponse;
import com.letraaletra.api.features.audit.infrastructure.presentation.mapper.AuditEventResponseMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Instant;
import java.util.UUID;

/**
 * Port Quarkus dos 3 controllers Spring de auditoria (GetAuditEvents,
 * GetUserAuditHistory, GetResourceAuditHistory) — onda 2. Clamp manual de
 * page/size idêntico a Pageables.clampPage/clampSize (page>=0; size<=0→20; teto 50).
 */
@Path("/admin/audit")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class AuditResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetAuditEventsInput, GetAuditEventsOutput> getAuditEventsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetUserAuditHistoryInput, GetAuditEventsOutput> getUserAuditHistoryUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetResourceAuditHistoryInput, GetAuditEventsOutput> getResourceAuditHistoryUseCase;

    @Blocking
    @GET
    public Response getAuditEvents(@Context RoutingContext context,
                                   @QueryParam("targetUserId") UUID targetUserId,
                                   @QueryParam("actorId") UUID actorId,
                                   @QueryParam("eventType") AuditEventType eventType,
                                   @QueryParam("category") AuditCategory category,
                                   @QueryParam("outcome") AuditOutcome outcome,
                                   @QueryParam("resourceType") AuditResourceType resourceType,
                                   @QueryParam("resourceId") String resourceId,
                                   @QueryParam("from") Instant from,
                                   @QueryParam("to") Instant to,
                                   @QueryParam("requestId") String requestId,
                                   @QueryParam("operationId") UUID operationId,
                                   @QueryParam("correlationId") String correlationId,
                                   @QueryParam("transactionId") UUID transactionId,
                                   @QueryParam("page") @jakarta.ws.rs.DefaultValue("0") int page,
                                   @QueryParam("size") @jakarta.ws.rs.DefaultValue("20") int size,
                                   @QueryParam("direction") @jakarta.ws.rs.DefaultValue("DESC") String direction) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetAuditEventsInput input = new GetAuditEventsInput(
                principal,
                targetUserId,
                actorId,
                eventType,
                category,
                outcome,
                resourceType,
                resourceId,
                from,
                to,
                requestId,
                operationId,
                correlationId,
                transactionId,
                clampPage(page),
                clampSize(size),
                "ASC".equalsIgnoreCase(direction)
        );

        GetAuditEventsOutput output = getAuditEventsUseCase.execute(input);

        PageResponse<AuditEventResponse> dto = AuditEventResponseMapper.toPageResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/user/{userId}")
    public Response getUserAuditHistory(@Context RoutingContext context,
                                        @PathParam("userId") UUID userId,
                                        @QueryParam("eventType") AuditEventType eventType,
                                        @QueryParam("category") AuditCategory category,
                                        @QueryParam("from") Instant from,
                                        @QueryParam("to") Instant to,
                                        @QueryParam("page") @jakarta.ws.rs.DefaultValue("0") int page,
                                        @QueryParam("size") @jakarta.ws.rs.DefaultValue("20") int size) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetUserAuditHistoryInput input = new GetUserAuditHistoryInput(
                principal,
                userId,
                eventType,
                category,
                from,
                to,
                clampPage(page),
                clampSize(size)
        );

        GetAuditEventsOutput output = getUserAuditHistoryUseCase.execute(input);

        PageResponse<AuditEventResponse> dto = AuditEventResponseMapper.toPageResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/resource/{type}/{id}")
    public Response getResourceAuditHistory(@Context RoutingContext context,
                                            @PathParam("type") String type,
                                            @PathParam("id") String id,
                                            @QueryParam("targetUserId") UUID targetUserId,
                                            @QueryParam("from") Instant from,
                                            @QueryParam("to") Instant to,
                                            @QueryParam("page") @jakarta.ws.rs.DefaultValue("0") int page,
                                            @QueryParam("size") @jakarta.ws.rs.DefaultValue("20") int size) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetResourceAuditHistoryInput input = new GetResourceAuditHistoryInput(
                principal,
                type,
                id,
                targetUserId,
                from,
                to,
                clampPage(page),
                clampSize(size)
        );

        GetAuditEventsOutput output = getResourceAuditHistoryUseCase.execute(input);

        PageResponse<AuditEventResponse> dto = AuditEventResponseMapper.toPageResponse(output);

        return ApiResponseHandler.success(dto);
    }

    private static int clampPage(int page) {
        return Math.max(0, page);
    }

    private static int clampSize(int size) {
        return size <= 0 ? 20 : Math.min(size, 50);
    }
}
