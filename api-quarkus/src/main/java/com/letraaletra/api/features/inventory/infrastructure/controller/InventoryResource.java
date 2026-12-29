package com.letraaletra.api.features.inventory.infrastructure.controller;

import com.letraaletra.api.features.inventory.application.input.ConsumeItemInput;
import com.letraaletra.api.features.inventory.application.input.EquipItemInput;
import com.letraaletra.api.features.inventory.application.input.GetUserItemsInput;
import com.letraaletra.api.features.inventory.application.input.RevokeItemInput;
import com.letraaletra.api.features.inventory.application.output.ConsumeItemOutput;
import com.letraaletra.api.features.inventory.application.output.EquipItemOutput;
import com.letraaletra.api.features.inventory.application.output.GetUserItemsOutput;
import com.letraaletra.api.features.inventory.application.output.RevokeItemOutput;
import com.letraaletra.api.features.inventory.infrastructure.presentation.dto.request.ConsumeItemRequest;
import com.letraaletra.api.features.inventory.infrastructure.presentation.dto.request.EquipItemRequest;
import com.letraaletra.api.features.inventory.infrastructure.presentation.dto.response.GetUserItemsResponse;
import com.letraaletra.api.features.inventory.infrastructure.presentation.dto.response.InventoryMovementsResponse;
import com.letraaletra.api.features.inventory.infrastructure.presentation.mapper.ConsumeItemMapper;
import com.letraaletra.api.features.inventory.infrastructure.presentation.mapper.EquipItemMapper;
import com.letraaletra.api.features.inventory.infrastructure.presentation.mapper.GetUserItemsMapper;
import com.letraaletra.api.features.inventory.infrastructure.presentation.mapper.RevokeItemMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Port Quarkus dos controllers Spring de inventory (base {@code /user}):
 * getUserItems, getUserItemsById, consume, equip, revoke (204 explicito).
 */
@Path("/user")
@Produces(MediaType.APPLICATION_JSON)
public class InventoryResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetUserItemsInput, GetUserItemsOutput> getUserItemsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ConsumeItemInput, ConsumeItemOutput> consumeItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<EquipItemInput, EquipItemOutput> equipItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RevokeItemInput, RevokeItemOutput> revokeItemUseCase;

    @Authenticated
    @Blocking
    @GET
    @Path("/items")
    public Response getUserItems(@Context RoutingContext context,
                                 @QueryParam("kind") String kind,
                                 @QueryParam("category") String category,
                                 @QueryParam("context") String contextFilter,
                                 @QueryParam("equipped") Boolean equipped) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetUserItemsInput input = GetUserItemsMapper.toInput(
                principal.auth(), kind, category, contextFilter, equipped);

        GetUserItemsOutput output = getUserItemsUseCase.execute(input);

        GetUserItemsResponse dto = GetUserItemsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/{userId}/items")
    public Response getUserItemsById(@PathParam("userId") UUID userId,
                                     @QueryParam("kind") String kind,
                                     @QueryParam("category") String category,
                                     @QueryParam("context") String contextFilter,
                                     @QueryParam("equipped") Boolean equipped) {
        GetUserItemsInput input = GetUserItemsMapper.toInput(
                userId, kind, category, contextFilter, equipped);

        GetUserItemsOutput output = getUserItemsUseCase.execute(input);

        GetUserItemsResponse dto = GetUserItemsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @POST
    @Path("/items/{itemId}/consume")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response consumeItem(@Context RoutingContext context,
                                @PathParam("itemId") UUID itemId,
                                @Valid ConsumeItemRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        ConsumeItemInput input = ConsumeItemMapper.toInput(principal.auth(), itemId, request);

        ConsumeItemOutput output = consumeItemUseCase.execute(input);

        InventoryMovementsResponse dto = ConsumeItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @POST
    @Path("/items/{itemId}/equip")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response equipItem(@Context RoutingContext context,
                              @PathParam("itemId") UUID itemId,
                              @Valid EquipItemRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        EquipItemInput input = EquipItemMapper.toInput(principal.auth(), itemId, request);

        EquipItemOutput output = equipItemUseCase.execute(input);

        InventoryMovementsResponse dto = EquipItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @DELETE
    @Path("/items/{itemId}")
    public Response revokeItem(@Context RoutingContext context,
                               @PathParam("itemId") UUID itemId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RevokeItemInput input = RevokeItemMapper.toInput(principal, itemId);

        revokeItemUseCase.execute(input);

        return ApiResponseHandler.success(null, Response.Status.NO_CONTENT.getStatusCode());
    }
}
