package com.letraaletra.api.features.offers.infrastructure.controller;

import com.letraaletra.api.features.offers.application.input.DeleteOfferInput;
import com.letraaletra.api.features.offers.application.input.DisableOfferInput;
import com.letraaletra.api.features.offers.application.input.EnableOfferInput;
import com.letraaletra.api.features.offers.application.input.FindOfferInput;
import com.letraaletra.api.features.offers.application.input.GetOffersInput;
import com.letraaletra.api.features.offers.application.input.RegisterOfferInput;
import com.letraaletra.api.features.offers.application.output.DeleteOfferOutput;
import com.letraaletra.api.features.offers.application.output.DisableOfferOutput;
import com.letraaletra.api.features.offers.application.output.EnableOfferOutput;
import com.letraaletra.api.features.offers.application.output.FindOfferOutput;
import com.letraaletra.api.features.offers.application.output.GetOffersOutput;
import com.letraaletra.api.features.offers.application.output.RegisterOfferOutput;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.request.RegisterOfferRequest;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.DeleteOfferResponse;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.DisableOfferResponse;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.EnableOfferResponse;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.FindOfferResponse;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.RegisterOfferResponse;
import com.letraaletra.api.features.offers.infrastructure.presentation.dto.response.offer.OfferResponse;
import com.letraaletra.api.features.offers.infrastructure.presentation.mapper.DeleteOfferMapper;
import com.letraaletra.api.features.offers.infrastructure.presentation.mapper.DisableOfferMapper;
import com.letraaletra.api.features.offers.infrastructure.presentation.mapper.EnableOfferMapper;
import com.letraaletra.api.features.offers.infrastructure.presentation.mapper.FindOfferMapper;
import com.letraaletra.api.features.offers.infrastructure.presentation.mapper.GetOffersMapper;
import com.letraaletra.api.features.offers.infrastructure.presentation.mapper.RegisterOfferMapper;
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
 * Port Quarkus dos controllers Spring de offers (base {@code /offer}):
 * register, find, list, delete, enable/disable (id apos o verbo).
 */
@Path("/offer")
@Produces(MediaType.APPLICATION_JSON)
public class OfferResource {

    private static final Set<String> OFFER_SORTS = Set.of("title", "price", "createdAt", "expiresAt", "active");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RegisterOfferInput, RegisterOfferOutput> registerOfferUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindOfferInput, FindOfferOutput> findOfferUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetOffersInput, GetOffersOutput> getOffersUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<DeleteOfferInput, DeleteOfferOutput> deleteOfferUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<EnableOfferInput, EnableOfferOutput> enableOfferUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<DisableOfferInput, DisableOfferOutput> disableOfferUseCase;

    @Authenticated
    @Blocking
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response registerOffer(@Context RoutingContext context,
                                  @Valid RegisterOfferRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RegisterOfferInput input = RegisterOfferMapper.toInput(principal, request);

        RegisterOfferOutput output = registerOfferUseCase.execute(input);

        RegisterOfferResponse dto = RegisterOfferMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/{offerId}")
    public Response findOffer(@PathParam("offerId") UUID offerId) {
        FindOfferInput input = FindOfferMapper.toInput(offerId);

        FindOfferOutput output = findOfferUseCase.execute(input);

        FindOfferResponse dto = FindOfferMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    public Response getOffers(@QueryParam("page") Integer page,
                              @QueryParam("size") Integer size,
                              @QueryParam("sort") List<String> sort) {
        GetOffersInput input = GetOffersMapper.toInput(
                PageQuery.sanitize(page, size, sort, OFFER_SORTS)
        );

        GetOffersOutput output = getOffersUseCase.execute(input);

        PageResponse<OfferResponse> dto = GetOffersMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @DELETE
    @Path("/{offerId}")
    public Response deleteOffer(@Context RoutingContext context,
                                @PathParam("offerId") UUID offerId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        DeleteOfferInput input = DeleteOfferMapper.toInput(principal, offerId);

        DeleteOfferOutput output = deleteOfferUseCase.execute(input);

        DeleteOfferResponse dto = DeleteOfferMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/enable/{offerId}")
    public Response enableOffer(@Context RoutingContext context,
                                @PathParam("offerId") UUID offerId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        EnableOfferInput input = EnableOfferMapper.toInput(principal, offerId);

        EnableOfferOutput output = enableOfferUseCase.execute(input);

        EnableOfferResponse dto = EnableOfferMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/disable/{offerId}")
    public Response disableOffer(@Context RoutingContext context,
                                 @PathParam("offerId") UUID offerId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        DisableOfferInput input = DisableOfferMapper.toInput(principal, offerId);

        DisableOfferOutput output = disableOfferUseCase.execute(input);

        DisableOfferResponse dto = DisableOfferMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
