package com.letraaletra.api.features.user.infrastructure.controller;

import com.letraaletra.api.features.transaction.infrastructure.presentation.dto.response.transaction.TransactionResponse;
import com.letraaletra.api.features.user.application.input.BanUserInput;
import com.letraaletra.api.features.user.application.input.CreateUserInput;
import com.letraaletra.api.features.user.application.input.GrantUserRewardInput;
import com.letraaletra.api.features.user.application.input.RevokeUserWalletInput;
import com.letraaletra.api.features.user.application.input.UnbanUserInput;
import com.letraaletra.api.features.user.application.output.CreateUserOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.BanUserRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.CreateUserRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.GrantUserRewardRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.RevokeUserWalletRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.CreateUserResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.BanUserMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.CreateUserMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.GrantUserRewardMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.RevokeUserWalletMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.UnbanUserMapper;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import com.letraaletra.api.features.user.application.input.FindUserByUsernameInput;
import com.letraaletra.api.features.user.application.input.GetMyProfileInput;
import com.letraaletra.api.features.user.application.input.GetMyTransactionsInput;
import com.letraaletra.api.features.user.application.input.GetUsersInput;
import com.letraaletra.api.features.user.application.output.FindUserByUsernameOutput;
import com.letraaletra.api.features.user.application.output.GetMyProfileOutput;
import com.letraaletra.api.features.user.application.output.GetMyTransactionsOutput;
import com.letraaletra.api.features.user.application.output.GetUsersOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.GetMyProfileResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.FindUserByUsernameMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.GetMyProfileMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.GetMyTransactionsMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.GetUsersMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;
import io.quarkus.security.Authenticated;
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
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus dos controllers Spring {@code GetMyProfileController},
 * {@code GetUsersController}, {@code FindUserByUsernameController} e
 * {@code GetMyTransactionsController}.
 */
@Path("/user")
@Produces(MediaType.APPLICATION_JSON)
public class UserQueryResource {

    private static final Set<String> USER_SORTS = Set.of("username", "email", "createdAt");
    private static final Set<String> TRANSACTION_SORTS = Set.of("createdAt", "amount");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CreateUserInput, CreateUserOutput> createUserUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetMyProfileInput, GetMyProfileOutput> getMyProfileUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetUsersInput, GetUsersOutput> getUsersUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindUserByUsernameInput, FindUserByUsernameOutput> findUserByUsernameUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetMyTransactionsInput, GetMyTransactionsOutput> getMyTransactionsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<BanUserInput, Void> banUserUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<UnbanUserInput, Void> unbanUserUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GrantUserRewardInput, Void> grantUserRewardUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RevokeUserWalletInput, Void> revokeUserWalletUseCase;

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Blocking
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response createUser(@Valid CreateUserRequest request) {
        CreateUserInput input = CreateUserMapper.toInput(request);

        CreateUserOutput output = createUserUseCase.execute(input);

        CreateUserResponse dto = CreateUserMapper.toResponse(output);

        return ApiResponseHandler.success(dto, Response.Status.CREATED.getStatusCode());
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/me")
    public Response getMyProfile(@Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetMyProfileInput input = GetMyProfileMapper.toInput(principal.auth());

        GetMyProfileOutput output = getMyProfileUseCase.execute(input);

        GetMyProfileResponse dto = GetMyProfileMapper.toResponse(output, connectionRegistry);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    public Response getUsers(@Context RoutingContext context,
                             @QueryParam("page") Integer page,
                             @QueryParam("size") Integer size,
                             @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetUsersInput input = GetUsersMapper.toInput(
                principal,
                PageQuery.sanitize(page, size, sort, USER_SORTS)
        );

        GetUsersOutput output = getUsersUseCase.execute(input);

        PageResponse<?> dto = GetUsersMapper.toResponse(output, connectionRegistry);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/username/{username}")
    public Response findUserByUsername(@Context RoutingContext context,
                                       @PathParam("username") @NotBlank String username,
                                       @QueryParam("page") Integer page,
                                       @QueryParam("size") Integer size,
                                       @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        FindUserByUsernameInput input = FindUserByUsernameMapper.toInput(
                principal,
                username,
                PageQuery.sanitize(page, size, sort, USER_SORTS)
        );

        FindUserByUsernameOutput output = findUserByUsernameUseCase.execute(input);

        PageResponse<?> dto = FindUserByUsernameMapper.toResponse(output, connectionRegistry);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/transactions")
    public Response getMyTransactions(@Context RoutingContext context,
                                      @QueryParam("page") Integer page,
                                      @QueryParam("size") Integer size,
                                      @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetMyTransactionsInput input = GetMyTransactionsMapper.toInput(
                principal,
                PageQuery.sanitize(page, size, sort, TRANSACTION_SORTS)
        );

        GetMyTransactionsOutput output = getMyTransactionsUseCase.execute(input);

        PageResponse<TransactionResponse> dto = GetMyTransactionsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/{userId}/ban")
    public Response ban(@Context RoutingContext context,
                        @PathParam("userId") UUID userId, @Valid BanUserRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        BanUserInput input = BanUserMapper.toInput(principal, userId, request);

        banUserUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/{userId}/unban")
    public Response unban(@Context RoutingContext context,
                          @PathParam("userId") UUID userId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        UnbanUserInput input = UnbanUserMapper.toInput(principal, userId);

        unbanUserUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/{userId}/grant-reward")
    public Response grantReward(@Context RoutingContext context,
                                @PathParam("userId") UUID userId, @Valid GrantUserRewardRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GrantUserRewardInput input = GrantUserRewardMapper.toInput(principal, userId, request);

        grantUserRewardUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/{userId}/wallet/revoke")
    public Response revokeWallet(@Context RoutingContext context,
                                 @PathParam("userId") UUID userId, @Valid RevokeUserWalletRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RevokeUserWalletInput input = RevokeUserWalletMapper.toInput(principal, userId, request);

        revokeUserWalletUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }
}
