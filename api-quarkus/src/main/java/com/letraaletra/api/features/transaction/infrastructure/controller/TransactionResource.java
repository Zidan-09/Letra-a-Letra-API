package com.letraaletra.api.features.transaction.infrastructure.controller;

import com.letraaletra.api.features.transaction.application.input.FindTransactionInput;
import com.letraaletra.api.features.transaction.application.input.FindTransactionsByUserInput;
import com.letraaletra.api.features.transaction.application.input.FindTransactionsByUserUsernameInput;
import com.letraaletra.api.features.transaction.application.input.GetTransactionsInput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionOutput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionsByUserOutput;
import com.letraaletra.api.features.transaction.application.output.FindTransactionsByUserUsernameOutput;
import com.letraaletra.api.features.transaction.application.output.GetTransactionsOutput;
import com.letraaletra.api.features.transaction.infrastructure.presentation.dto.response.FindTransactionResponse;
import com.letraaletra.api.features.transaction.infrastructure.presentation.dto.response.transaction.TransactionResponse;
import com.letraaletra.api.features.transaction.infrastructure.presentation.mapper.FindTransactionMapper;
import com.letraaletra.api.features.transaction.infrastructure.presentation.mapper.FindTransactionsByUserMapper;
import com.letraaletra.api.features.transaction.infrastructure.presentation.mapper.FindTransactionsByUserUsernameMapper;
import com.letraaletra.api.features.transaction.infrastructure.presentation.mapper.GetTransactionsMapper;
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
 * Port Quarkus dos controllers Spring {@code GetTransactionsController},
 * {@code FindTransactionController}, {@code FindTransactionByUserController} e
 * {@code FindTransactionByUserUsernameController} (onda 2).
 */
@Path("/transaction")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class TransactionResource {

    private static final Set<String> TRANSACTION_SORTS = Set.of("createdAt", "amount");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetTransactionsInput, GetTransactionsOutput> getTransactionsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindTransactionInput, FindTransactionOutput> findTransactionUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindTransactionsByUserInput, FindTransactionsByUserOutput> findTransactionByUserUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindTransactionsByUserUsernameInput, FindTransactionsByUserUsernameOutput> findTransactionsByUserUsernameUseCase;

    @Blocking
    @GET
    public Response getTransactions(@Context RoutingContext context,
                                    @QueryParam("page") Integer page,
                                    @QueryParam("size") Integer size,
                                    @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetTransactionsInput input = GetTransactionsMapper.toInput(
                principal,
                PageQuery.sanitize(page, size, sort, TRANSACTION_SORTS)
        );

        GetTransactionsOutput output = getTransactionsUseCase.execute(input);

        PageResponse<TransactionResponse> dto = GetTransactionsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/{transactionId}")
    public Response findTransaction(@Context RoutingContext context,
                                    @PathParam("transactionId") UUID transactionId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        FindTransactionInput input = FindTransactionMapper.toInput(principal, transactionId);

        FindTransactionOutput output = findTransactionUseCase.execute(input);

        FindTransactionResponse dto = FindTransactionMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/user/{userId}")
    public Response findByUser(@Context RoutingContext context,
                               @PathParam("userId") UUID userId,
                               @QueryParam("page") Integer page,
                               @QueryParam("size") Integer size,
                               @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        FindTransactionsByUserInput input = FindTransactionsByUserMapper.toInput(
                principal,
                userId,
                PageQuery.sanitize(page, size, sort, TRANSACTION_SORTS)
        );

        FindTransactionsByUserOutput output = findTransactionByUserUseCase.execute(input);

        PageResponse<TransactionResponse> dto = FindTransactionsByUserMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @GET
    @Path("/user/username/{username}")
    public Response findByUsername(@Context RoutingContext context,
                                   @PathParam("username") String username,
                                   @QueryParam("page") Integer page,
                                   @QueryParam("size") Integer size,
                                   @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        FindTransactionsByUserUsernameInput input = FindTransactionsByUserUsernameMapper.toInput(
                principal,
                username,
                PageQuery.sanitize(page, size, sort, TRANSACTION_SORTS)
        );

        FindTransactionsByUserUsernameOutput output = findTransactionsByUserUsernameUseCase.execute(input);

        PageResponse<TransactionResponse> dto = FindTransactionsByUserUsernameMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }
}
