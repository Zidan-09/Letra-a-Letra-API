package com.letraaletra.api.features.shop.infrastructure.controller;

import com.letraaletra.api.features.shop.application.input.BuyOfferInput;
import com.letraaletra.api.features.shop.application.output.BuyOfferOutput;
import com.letraaletra.api.features.shop.application.output.GetActiveOffersOutput;
import com.letraaletra.api.features.shop.application.usecase.GetActiveOffersUseCase;
import com.letraaletra.api.features.shop.infrastructure.presentation.dto.response.BuyStoreOfferResponse;
import com.letraaletra.api.features.shop.infrastructure.presentation.dto.response.GetActiveOffersResponse;
import com.letraaletra.api.features.shop.infrastructure.presentation.mapper.BuyStoreOfferMapper;
import com.letraaletra.api.features.shop.infrastructure.presentation.mapper.GetActiveOffersMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Port Quarkus dos controllers Spring de shop (base {@code /shop/offers}):
 * ofertas ativas ({@code execute(null)}) e compra por id.
 */
@Path("/shop/offers")
@Produces(MediaType.APPLICATION_JSON)
public class ShopResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<Void, GetActiveOffersOutput> getActiveOffersUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<BuyOfferInput, BuyOfferOutput> buyOfferUseCase;

    @Authenticated
    @Blocking
    @GET
    public Response getActiveOffers() {
        GetActiveOffersOutput output = getActiveOffersUseCase.execute(null);

        GetActiveOffersResponse dto = GetActiveOffersMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @POST
    @Path("/{offerId}/buy")
    public Response buyOffer(@Context RoutingContext context,
                             @PathParam("offerId") UUID offerId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        BuyOfferInput input = BuyStoreOfferMapper.toInput(principal.auth(), offerId);

        BuyOfferOutput output = buyOfferUseCase.execute(input);

        BuyStoreOfferResponse dto = BuyStoreOfferMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
