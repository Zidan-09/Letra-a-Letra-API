package com.letraaletra.api.features.ticket.infrastructure.controller;

import com.letraaletra.api.features.ticket.application.input.CreateTicketInput;
import com.letraaletra.api.features.ticket.application.input.GetMyTicketsInput;
import com.letraaletra.api.features.ticket.application.input.GetTicketByIdInput;
import com.letraaletra.api.features.ticket.application.output.CreateTicketOutput;
import com.letraaletra.api.features.ticket.application.output.GetMyTicketsOutput;
import com.letraaletra.api.features.ticket.application.output.GetTicketByIdOutput;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.request.CreateTicketRequest;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.response.CreateTicketResponse;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.response.ticket.TicketResponse;
import com.letraaletra.api.features.ticket.infrastructure.presentation.mapper.CreateTicketMapper;
import com.letraaletra.api.features.ticket.infrastructure.presentation.mapper.GetMyTicketsMapper;
import com.letraaletra.api.features.ticket.infrastructure.presentation.mapper.GetTicketByIdMapper;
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
import jakarta.ws.rs.POST;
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
 * Port Quarkus dos controllers Spring {@code CreateTicketController},
 * {@code GetMyTicketsController} e {@code GetTicketByIdController} (onda 2).
 */
@Path("/ticket")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class TicketResource {

    private static final Set<String> TICKET_SORTS = Set.of("createdAt", "status", "category", "subject");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CreateTicketInput, CreateTicketOutput> createTicketUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetMyTicketsInput, GetMyTicketsOutput> getMyTicketsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetTicketByIdInput, GetTicketByIdOutput> getTicketByIdUseCase;

    @Blocking
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(@Context RoutingContext context, @Valid CreateTicketRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        CreateTicketInput input = CreateTicketMapper.toInput(principal, request);

        CreateTicketOutput output = createTicketUseCase.execute(input);

        CreateTicketResponse dto = CreateTicketMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/my")
    public Response getMyTickets(@Context RoutingContext context,
                                 @QueryParam("page") Integer page,
                                 @QueryParam("size") Integer size,
                                 @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetMyTicketsInput input = GetMyTicketsMapper.toInput(
                principal,
                PageQuery.sanitize(page, size, sort, TICKET_SORTS)
        );

        GetMyTicketsOutput output = getMyTicketsUseCase.execute(input);

        PageResponse<TicketResponse> dto = GetMyTicketsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/{ticketId}")
    public Response getTicketById(@Context RoutingContext context,
                                  @PathParam("ticketId") UUID ticketId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetTicketByIdInput input = GetTicketByIdMapper.toInput(principal, ticketId);

        GetTicketByIdOutput output = getTicketByIdUseCase.execute(input);

        TicketResponse dto = GetTicketByIdMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
