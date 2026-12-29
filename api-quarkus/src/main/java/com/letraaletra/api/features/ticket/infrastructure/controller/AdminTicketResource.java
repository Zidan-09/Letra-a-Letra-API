package com.letraaletra.api.features.ticket.infrastructure.controller;

import com.letraaletra.api.features.ticket.application.input.FindTicketsByUserUsernameInput;
import com.letraaletra.api.features.ticket.application.input.GetTicketsInput;
import com.letraaletra.api.features.ticket.application.input.ResolveTicketInput;
import com.letraaletra.api.features.ticket.application.output.FindTicketsByUserUsernameOutput;
import com.letraaletra.api.features.ticket.application.output.GetTicketsOutput;
import com.letraaletra.api.features.ticket.application.output.ResolveTicketOutput;
import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketStatus;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.request.ResolveTicketRequest;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.response.ResolveTicketResponse;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.response.ticket.TicketResponse;
import com.letraaletra.api.features.ticket.infrastructure.presentation.mapper.FindTicketsByUserUsernameMapper;
import com.letraaletra.api.features.ticket.infrastructure.presentation.mapper.GetTicketsMapper;
import com.letraaletra.api.features.ticket.infrastructure.presentation.mapper.ResolveTicketMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus dos controllers Spring {@code GetTicketsController},
 * {@code FindTicketsByUserUsernameController} e {@code ResolveTicketController}
 * (onda 2). Resolve aceita body ausente (mapper null-safe).
 */
@Path("/admin/ticket")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class AdminTicketResource {

    private static final Set<String> TICKET_SORTS = Set.of("createdAt", "status", "category", "subject");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetTicketsInput, GetTicketsOutput> getTicketsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindTicketsByUserUsernameInput, FindTicketsByUserUsernameOutput> findTicketsByUserUsernameUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ResolveTicketInput, ResolveTicketOutput> resolveTicketUseCase;

    @Blocking
    @GET
    public Response getTickets(@Context RoutingContext context,
                               @QueryParam("status") TicketStatus status,
                               @QueryParam("category") TicketCategory category,
                               @QueryParam("userId") UUID userId,
                               @QueryParam("page") Integer page,
                               @QueryParam("size") Integer size,
                               @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetTicketsInput input = GetTicketsMapper.toInput(
                principal,
                status,
                category,
                userId,
                PageQuery.sanitize(page, size, sort, TICKET_SORTS)
        );

        GetTicketsOutput output = getTicketsUseCase.execute(input);

        PageResponse<TicketResponse> dto = GetTicketsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/user/username/{username}")
    public Response findByUsername(@Context RoutingContext context,
                                   @PathParam("username") String username,
                                   @QueryParam("page") Integer page,
                                   @QueryParam("size") Integer size,
                                   @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        FindTicketsByUserUsernameInput input = FindTicketsByUserUsernameMapper.toInput(
                principal,
                username,
                PageQuery.sanitize(page, size, sort, TICKET_SORTS)
        );

        FindTicketsByUserUsernameOutput output = findTicketsByUserUsernameUseCase.execute(input);

        PageResponse<TicketResponse> dto = FindTicketsByUserUsernameMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @PATCH
    @Path("/{ticketId}/resolve")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response resolve(@Context RoutingContext context,
                            @PathParam("ticketId") UUID ticketId,
                            @Valid ResolveTicketRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        ResolveTicketInput input = ResolveTicketMapper.toInput(principal, ticketId, request);

        ResolveTicketOutput output = resolveTicketUseCase.execute(input);

        ResolveTicketResponse dto = ResolveTicketMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
