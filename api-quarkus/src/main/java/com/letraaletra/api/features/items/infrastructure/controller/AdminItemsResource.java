package com.letraaletra.api.features.items.infrastructure.controller;

import com.letraaletra.api.features.items.application.input.CreateItemInput;
import com.letraaletra.api.features.items.application.input.DeleteItemInput;
import com.letraaletra.api.features.items.application.input.DisableItemInput;
import com.letraaletra.api.features.items.application.input.EnableItemInput;
import com.letraaletra.api.features.items.application.input.GetItemInput;
import com.letraaletra.api.features.items.application.input.ListItemsInput;
import com.letraaletra.api.features.items.application.input.UpdateItemInput;
import com.letraaletra.api.features.items.application.output.CreateItemOutput;
import com.letraaletra.api.features.items.application.output.DeleteItemOutput;
import com.letraaletra.api.features.items.application.output.DisableItemOutput;
import com.letraaletra.api.features.items.application.output.EnableItemOutput;
import com.letraaletra.api.features.items.application.output.GetItemOutput;
import com.letraaletra.api.features.items.application.output.ListItemsOutput;
import com.letraaletra.api.features.items.application.output.UpdateItemOutput;
import com.letraaletra.api.features.items.infrastructure.presentation.dto.request.CreateItemRequest;
import com.letraaletra.api.features.items.infrastructure.presentation.dto.request.UpdateItemRequest;
import com.letraaletra.api.features.items.infrastructure.presentation.dto.response.ItemResponse;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.CreateItemMapper;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.DeleteItemMapper;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.DisableItemMapper;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.EnableItemMapper;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.GetItemMapper;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.ListItemsMapper;
import com.letraaletra.api.features.items.infrastructure.presentation.mapper.UpdateItemMapper;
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
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus dos controllers Spring de items (base {@code /admin}):
 * create/update multipart, get, list, delete, enable, disable.
 */
@Path("/admin/items")
@Produces(MediaType.APPLICATION_JSON)
public class AdminItemsResource {

    private static final Set<String> ITEM_SORTS = Set.of("name", "kind", "category", "available");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CreateItemInput, CreateItemOutput> createItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<UpdateItemInput, UpdateItemOutput> updateItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetItemInput, GetItemOutput> getItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ListItemsInput, ListItemsOutput> listItemsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<DeleteItemInput, DeleteItemOutput> deleteItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<EnableItemInput, EnableItemOutput> enableItemUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<DisableItemInput, DisableItemOutput> disableItemUseCase;

    @Authenticated
    @Blocking
    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public Response createItem(@Context RoutingContext context,
                               @Valid @RestForm("name") String name,
                               @Valid @RestForm("kind") com.letraaletra.api.features.items.domain.ItemKind kind,
                               @RestForm("category") com.letraaletra.api.features.items.domain.equippable.EquippableCategory category,
                               @RestForm("context") com.letraaletra.api.features.items.domain.equippable.EquippableContext itemContext,
                               @RestForm("effectKind") String effectKind,
                               @RestForm("effectType") com.letraaletra.api.features.items.domain.effect.EffectType effectType,
                               @RestForm("magnitude") Integer magnitude,
                               @RestForm("durationMinutes") Integer durationMinutes,
                               @RestForm("asset") FileUpload asset) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        CreateItemRequest request = new CreateItemRequest(name, kind, category, itemContext,
                effectKind, effectType, magnitude, durationMinutes);

        CreateItemInput input = CreateItemMapper.toInput(principal, request, asset);

        CreateItemOutput output = createItemUseCase.execute(input);

        ItemResponse dto = CreateItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PUT
    @Path("/{itemId}")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public Response updateItem(@Context RoutingContext context,
                               @PathParam("itemId") UUID itemId,
                               @RestForm("name") String name,
                               @RestForm("available") Boolean available,
                               @RestForm("category") com.letraaletra.api.features.items.domain.equippable.EquippableCategory category,
                               @RestForm("context") com.letraaletra.api.features.items.domain.equippable.EquippableContext itemContext,
                               @RestForm("effectKind") String effectKind,
                               @RestForm("effectType") com.letraaletra.api.features.items.domain.effect.EffectType effectType,
                               @RestForm("magnitude") Integer magnitude,
                               @RestForm("durationMinutes") Integer durationMinutes,
                               @RestForm("isNewAsset") boolean isNewAsset,
                               @RestForm("asset") FileUpload asset) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        UpdateItemRequest request = new UpdateItemRequest(name, available, category, itemContext,
                effectKind, effectType, magnitude, durationMinutes, isNewAsset);

        UpdateItemInput input = UpdateItemMapper.toInput(principal, itemId, request, asset);

        UpdateItemOutput output = updateItemUseCase.execute(input);

        ItemResponse dto = UpdateItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/{itemId}")
    public Response getItem(@Context RoutingContext context,
                            @PathParam("itemId") UUID itemId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetItemInput input = GetItemMapper.toInput(principal, itemId);

        GetItemOutput output = getItemUseCase.execute(input);

        ItemResponse dto = GetItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    public Response listItems(@Context RoutingContext context,
                              @QueryParam("kind") String kind,
                              @QueryParam("category") String category,
                              @QueryParam("available") Boolean available,
                              @QueryParam("page") Integer page,
                              @QueryParam("size") Integer size,
                              @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        ListItemsInput input = ListItemsMapper.toInput(
                principal,
                kind,
                category,
                available,
                PageQuery.sanitize(page, size, sort, ITEM_SORTS)
        );

        ListItemsOutput output = listItemsUseCase.execute(input);

        PageResponse<ItemResponse> dto = ListItemsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @DELETE
    @Path("/{itemId}")
    public Response deleteItem(@Context RoutingContext context,
                               @PathParam("itemId") UUID itemId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        DeleteItemInput input = DeleteItemMapper.toInput(principal, itemId);

        DeleteItemOutput output = deleteItemUseCase.execute(input);

        ItemResponse dto = DeleteItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/{itemId}/enable")
    public Response enableItem(@Context RoutingContext context,
                               @PathParam("itemId") UUID itemId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        EnableItemInput input = EnableItemMapper.toInput(principal, itemId);

        EnableItemOutput output = enableItemUseCase.execute(input);

        ItemResponse dto = EnableItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/{itemId}/disable")
    public Response disableItem(@Context RoutingContext context,
                                @PathParam("itemId") UUID itemId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        DisableItemInput input = DisableItemMapper.toInput(principal, itemId);

        DisableItemOutput output = disableItemUseCase.execute(input);

        ItemResponse dto = DisableItemMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
