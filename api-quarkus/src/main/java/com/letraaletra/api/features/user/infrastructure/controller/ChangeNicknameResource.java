package com.letraaletra.api.features.user.infrastructure.controller;

import com.letraaletra.api.features.user.application.input.ChangeNicknameInput;
import com.letraaletra.api.features.user.application.output.ChangeNicknameOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.ChangeNicknameRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.ChangeNicknameResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.ChangeNicknameMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Port Quarkus do {@code ChangeNicknameController} Spring (PATCH /user/nickname).
 */
@Path("/user/nickname")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ChangeNicknameResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ChangeNicknameInput, ChangeNicknameOutput> setNicknameUseCase;

    @Authenticated
    @Blocking
    @PATCH
    public Response handle(@jakarta.ws.rs.core.Context io.vertx.ext.web.RoutingContext context,
                           @Valid ChangeNicknameRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        ChangeNicknameInput input = ChangeNicknameMapper.toInput(principal.auth(), request);

        ChangeNicknameOutput output = setNicknameUseCase.execute(input);

        ChangeNicknameResponse dto = ChangeNicknameMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
