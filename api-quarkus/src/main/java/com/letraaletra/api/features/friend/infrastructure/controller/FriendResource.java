package com.letraaletra.api.features.friend.infrastructure.controller;

import com.letraaletra.api.features.friend.application.input.AcceptFriendRequestInput;
import com.letraaletra.api.features.friend.application.input.CancelFriendRequestInput;
import com.letraaletra.api.features.friend.application.input.GetFriendListInput;
import com.letraaletra.api.features.friend.application.input.GetFriendPendingRequestsInput;
import com.letraaletra.api.features.friend.application.input.GetSentPendingRequestsInput;
import com.letraaletra.api.features.friend.application.input.RejectFriendRequestInput;
import com.letraaletra.api.features.friend.application.input.RemoveFriendInput;
import com.letraaletra.api.features.friend.application.input.SendFriendRequestInput;
import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.features.friend.application.output.GetFriendPendingRequestsOutput;
import com.letraaletra.api.features.friend.application.output.GetSentPendingRequestsOutput;
import com.letraaletra.api.features.friend.application.output.SendFriendRequestOutput;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.request.AcceptFriendRequestRequest;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.request.CancelFriendRequestRequest;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.request.RejectFriendRequestRequest;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.request.RemoveFriendRequest;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.request.SendFriendRequestRequest;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.GetFriendPendingRequestsResponse;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.GetSentPendingRequestsResponse;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.SendFriendRequestResponse;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.friend.FriendResponse;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.AcceptFriendRequestMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.CancelFriendRequestMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.GetFriendListMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.GetFriendPendingRequestsMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.GetSentPendingRequestsMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.RejectFriendRequestMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.RemoveFriendMapper;
import com.letraaletra.api.features.friend.infrastructure.presentation.mapper.SendFriendRequestMapper;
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
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Set;

/**
 * Port Quarkus dos controllers Spring de friend (base {@code /friend}):
 * request/accept/reject/remove/cancel, lista, pending e pending/sent.
 */
@Path("/friend")
@Produces(MediaType.APPLICATION_JSON)
public class FriendResource {

    private static final Set<String> FRIEND_SORTS = Set.of("requestDate", "status");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<SendFriendRequestInput, SendFriendRequestOutput> addFriendUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<AcceptFriendRequestInput, Void> acceptFriendRequestUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RejectFriendRequestInput, Void> rejectFriendRequestUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RemoveFriendInput, Void> removeFriendUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CancelFriendRequestInput, Void> cancelFriendRequestUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetFriendListInput, GetFriendListOutput> getFriendListUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetFriendPendingRequestsInput, GetFriendPendingRequestsOutput> getFriendPendingRequestsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetSentPendingRequestsInput, GetSentPendingRequestsOutput> getSentPendingRequestsUseCase;

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Authenticated
    @Blocking
    @POST
    @Path("/request")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response sendFriendRequest(@Context RoutingContext context,
                                      @Valid SendFriendRequestRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        SendFriendRequestInput input = SendFriendRequestMapper.toInput(principal.auth(), request.friendId());

        SendFriendRequestOutput output = addFriendUseCase.execute(input);

        SendFriendRequestResponse dto = SendFriendRequestMapper.toResponse(output, principal.auth(), connectionRegistry);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/accept")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response acceptFriendRequest(@Context RoutingContext context,
                                        @Valid AcceptFriendRequestRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        AcceptFriendRequestInput input = AcceptFriendRequestMapper.toInput(principal.auth(), request.friendId());

        acceptFriendRequestUseCase.execute(input);

        return ApiResponseHandler.success(null);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/reject")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response rejectFriendRequest(@Context RoutingContext context,
                                        @Valid RejectFriendRequestRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RejectFriendRequestInput input = RejectFriendRequestMapper.toInput(principal.auth(), request.friendId());

        rejectFriendRequestUseCase.execute(input);

        return ApiResponseHandler.success(null);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/remove")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response removeFriend(@Context RoutingContext context,
                                 @Valid RemoveFriendRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RemoveFriendInput input = RemoveFriendMapper.toInput(principal.auth(), request.friendId());

        removeFriendUseCase.execute(input);

        return ApiResponseHandler.success(null);
    }

    @Authenticated
    @Blocking
    @PATCH
    @Path("/cancel")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response cancelFriendRequest(@Context RoutingContext context,
                                        @Valid CancelFriendRequestRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        CancelFriendRequestInput input = CancelFriendRequestMapper.toInput(principal.auth(), request.friendId());

        cancelFriendRequestUseCase.execute(input);

        return ApiResponseHandler.success(null);
    }

    @Authenticated
    @Blocking
    @GET
    public Response getFriendList(@Context RoutingContext context,
                                  @QueryParam("page") Integer page,
                                  @QueryParam("size") Integer size,
                                  @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetFriendListInput input = GetFriendListMapper.toInput(
                principal.auth(),
                PageQuery.sanitize(page, size, sort, FRIEND_SORTS)
        );

        GetFriendListOutput output = getFriendListUseCase.execute(input);

        PageResponse<FriendResponse> dto = GetFriendListMapper.toResponse(output, principal.auth(), connectionRegistry);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/pending")
    public Response getFriendPendingRequests(@Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetFriendPendingRequestsInput input = GetFriendPendingRequestsMapper.toInput(principal.auth());

        GetFriendPendingRequestsOutput output = getFriendPendingRequestsUseCase.execute(input);

        GetFriendPendingRequestsResponse dto = GetFriendPendingRequestsMapper.toResponse(output, principal.auth(), connectionRegistry);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/pending/sent")
    public Response getSentPendingRequests(@Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetSentPendingRequestsInput input = GetSentPendingRequestsMapper.toInput(principal.auth());

        GetSentPendingRequestsOutput output = getSentPendingRequestsUseCase.execute(input);

        GetSentPendingRequestsResponse dto = GetSentPendingRequestsMapper.toResponse(output, principal.auth(), connectionRegistry);

        return ApiResponseHandler.success(dto);
    }
}
