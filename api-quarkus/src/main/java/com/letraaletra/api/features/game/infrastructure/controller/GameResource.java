package com.letraaletra.api.features.game.infrastructure.controller;

import com.letraaletra.api.features.game.application.input.FindActiveGameByRoomNameInput;
import com.letraaletra.api.features.game.application.input.FindByCodeInput;
import com.letraaletra.api.features.game.application.input.GetActiveGamesInput;
import com.letraaletra.api.features.game.application.input.GetGamesInput;
import com.letraaletra.api.features.game.application.input.GetPublicGamesInput;
import com.letraaletra.api.features.game.application.output.FindActiveGameByRoomNameOutput;
import com.letraaletra.api.features.game.application.output.FindByCodeOutput;
import com.letraaletra.api.features.game.application.output.GetActiveGamesOutput;
import com.letraaletra.api.features.game.application.output.GetGamesOutput;
import com.letraaletra.api.features.game.application.output.GetPublicGamesOutput;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.FindByCodeResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.game.GameResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.FindActiveGameByRoomNameMapper;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.FindByCodeMapper;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.GetActiveGamesMapper;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.GetGamesMapper;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.GetPublicGamesMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.SuccessResponse;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * Port Quarkus dos 5 controllers Spring de game (base {@code /game}):
 * public, lista (admin), active, code/{code} e active/room-name/{roomName}.
 */
@Path("/game")
@Produces(MediaType.APPLICATION_JSON)
public class GameResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetPublicGamesInput, GetPublicGamesOutput> getPublicGamesUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetGamesInput, GetGamesOutput> getGamesUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetActiveGamesInput, GetActiveGamesOutput> getActiveGamesUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindByCodeInput, FindByCodeOutput> findByCodeUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindActiveGameByRoomNameInput, FindActiveGameByRoomNameOutput> findActiveGameByRoomNameUseCase;

    @GET
    @Path("/public")
    @Blocking
    public Response getPublicGames(
            @QueryParam("page") Integer page,
            @QueryParam("size") Integer size,
            @QueryParam("sort") List<String> sorts
    ) {
        GetPublicGamesInput input = GetPublicGamesMapper.toInput(page, size, sorts);
        GetPublicGamesOutput output = getPublicGamesUseCase.execute(input);
        PageResponse<GameResponse> dto = GetPublicGamesMapper.toResponse(output);
        return ApiResponseHandler.success(dto);
    }

    @GET
    @Blocking
    public Response getGames(
            @Context RoutingContext context,
            @QueryParam("page") Integer page,
            @QueryParam("size") Integer size,
            @QueryParam("sort") List<String> sorts
    ) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);
        GetGamesInput input = GetGamesMapper.toInput(principal, page, size, sorts);
        GetGamesOutput output = getGamesUseCase.execute(input);
        PageResponse<GameResponse> dto = GetGamesMapper.toResponse(output);
        return ApiResponseHandler.success(dto);
    }

    @GET
    @Path("/active")
    @Blocking
    public Response getActiveGames(
            @Context RoutingContext context,
            @QueryParam("page") Integer page,
            @QueryParam("size") Integer size,
            @QueryParam("sort") List<String> sorts
    ) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);
        GetActiveGamesInput input = GetActiveGamesMapper.toInput(principal, page, size, sorts);
        GetActiveGamesOutput output = getActiveGamesUseCase.execute(input);
        PageResponse<GameResponse> dto = GetActiveGamesMapper.toResponse(output);
        return ApiResponseHandler.success(dto);
    }

    @GET
    @Path("/code/{code}")
    @Blocking
    public Response getGameByCode(@PathParam("code") @NotBlank String code) {
        FindByCodeInput input = FindByCodeMapper.toInput(code);
        FindByCodeOutput output = findByCodeUseCase.execute(input);
        FindByCodeResponse dto = FindByCodeMapper.toResponse(output);
        return ApiResponseHandler.success(dto);
    }

    @GET
    @Path("/active/room-name/{roomName}")
    @Blocking
    public Response findActiveGameByRoomName(
            @Context RoutingContext context,
            @PathParam("roomName") @NotBlank String roomName,
            @QueryParam("page") Integer page,
            @QueryParam("size") Integer size,
            @QueryParam("sort") List<String> sorts
    ) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);
        FindActiveGameByRoomNameInput input = FindActiveGameByRoomNameMapper.toInput(principal, roomName, page, size, sorts);
        FindActiveGameByRoomNameOutput output = findActiveGameByRoomNameUseCase.execute(input);
        PageResponse<GameResponse> dto = FindActiveGameByRoomNameMapper.toResponse(output);
        return ApiResponseHandler.success(dto);
    }
}
