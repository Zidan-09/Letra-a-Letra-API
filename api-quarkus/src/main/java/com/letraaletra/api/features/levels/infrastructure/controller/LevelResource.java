package com.letraaletra.api.features.levels.infrastructure.controller;

import com.letraaletra.api.features.levels.application.input.CreateLevelInput;
import com.letraaletra.api.features.levels.application.input.FindLevelByValueInput;
import com.letraaletra.api.features.levels.application.input.FindLevelInput;
import com.letraaletra.api.features.levels.application.input.GetLevelsInput;
import com.letraaletra.api.features.levels.application.input.UpdateLevelInput;
import com.letraaletra.api.features.levels.application.output.CreateLevelOutput;
import com.letraaletra.api.features.levels.application.output.FindLevelByValueOutput;
import com.letraaletra.api.features.levels.application.output.FindLevelOutput;
import com.letraaletra.api.features.levels.application.output.GetLevelsOutput;
import com.letraaletra.api.features.levels.application.output.UpdateLevelOutput;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.request.CreateLevelRequest;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.request.UpdateLevelRequest;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.response.CreateLevelResponse;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.response.FindLevelByValueResponse;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.response.FindLevelResponse;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.response.UpdateLevelResponse;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.response.level.LevelResponse;
import com.letraaletra.api.features.levels.infrastructure.presentation.mapper.CreateLevelMapper;
import com.letraaletra.api.features.levels.infrastructure.presentation.mapper.FindLevelByValueMapper;
import com.letraaletra.api.features.levels.infrastructure.presentation.mapper.FindLevelMapper;
import com.letraaletra.api.features.levels.infrastructure.presentation.mapper.GetLevelsMapper;
import com.letraaletra.api.features.levels.infrastructure.presentation.mapper.UpdateLevelMapper;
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
import jakarta.ws.rs.PUT;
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
 * Port Quarkus dos controllers Spring de levels (base {@code /level}):
 * create, update, find, findByValue, list.
 */
@Path("/level")
@Produces(MediaType.APPLICATION_JSON)
public class LevelResource {

    private static final Set<String> LEVEL_SORTS = Set.of("level");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CreateLevelInput, CreateLevelOutput> createLevelUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<UpdateLevelInput, UpdateLevelOutput> updateLevelUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindLevelInput, FindLevelOutput> findLevelUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindLevelByValueInput, FindLevelByValueOutput> findLevelByValueUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetLevelsInput, GetLevelsOutput> getLevelsUseCase;

    @Authenticated
    @Blocking
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response createLevel(@Context RoutingContext context,
                                @Valid CreateLevelRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        CreateLevelInput input = CreateLevelMapper.toInput(principal, request);

        CreateLevelOutput output = createLevelUseCase.execute(input);

        CreateLevelResponse dto = CreateLevelMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PUT
    @Path("/{levelId}")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response updateLevel(@Context RoutingContext context,
                                @PathParam("levelId") UUID levelId,
                                @Valid UpdateLevelRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        UpdateLevelInput input = UpdateLevelMapper.toInput(principal, levelId, request);

        UpdateLevelOutput output = updateLevelUseCase.execute(input);

        UpdateLevelResponse dto = UpdateLevelMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/{levelId}")
    public Response findLevel(@PathParam("levelId") UUID levelId) {
        FindLevelInput input = FindLevelMapper.toInput(levelId);

        FindLevelOutput output = findLevelUseCase.execute(input);

        FindLevelResponse dto = FindLevelMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/value/{value}")
    public Response findLevelByValue(@PathParam("value") Integer value) {
        FindLevelByValueInput input = FindLevelByValueMapper.toInput(value);

        FindLevelByValueOutput output = findLevelByValueUseCase.execute(input);

        FindLevelByValueResponse dto = FindLevelByValueMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    public Response getLevels(@QueryParam("page") Integer page,
                              @QueryParam("size") Integer size,
                              @QueryParam("sort") List<String> sort) {
        GetLevelsInput input = GetLevelsMapper.toInput(
                PageQuery.sanitize(page, size, sort, LEVEL_SORTS)
        );

        GetLevelsOutput output = getLevelsUseCase.execute(input);

        PageResponse<LevelResponse> dto = GetLevelsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
