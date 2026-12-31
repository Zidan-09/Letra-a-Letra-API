package com.letraaletra.api.features.user.infrastructure.controller;

import com.letraaletra.api.features.user.application.input.LinkEmailAccountInput;
import com.letraaletra.api.features.user.application.input.LinkGoogleAccountInput;
import com.letraaletra.api.features.user.application.output.LinkAccountOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.LinkEmailAccountRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.LinkGoogleAccountRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.LinkAccountResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.LinkAccountMapper;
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
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/user/link")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserLinkResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<LinkEmailAccountInput, LinkAccountOutput> linkEmailAccountUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<LinkGoogleAccountInput, LinkAccountOutput> linkGoogleAccountUseCase;

    @Authenticated
    @Blocking
    @POST
    @Path("/email")
    public Response linkEmail(@Valid LinkEmailAccountRequest request, @Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        LinkEmailAccountInput input = LinkAccountMapper.toLinkEmailInput(principal.auth(), request);

        LinkAccountOutput output = linkEmailAccountUseCase.execute(input);

        LinkAccountResponse dto = LinkAccountMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @POST
    @Path("/google")
    public Response linkGoogle(@Valid LinkGoogleAccountRequest request, @Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        LinkGoogleAccountInput input = LinkAccountMapper.toLinkGoogleInput(principal.auth(), request);

        LinkAccountOutput output = linkGoogleAccountUseCase.execute(input);

        LinkAccountResponse dto = LinkAccountMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
