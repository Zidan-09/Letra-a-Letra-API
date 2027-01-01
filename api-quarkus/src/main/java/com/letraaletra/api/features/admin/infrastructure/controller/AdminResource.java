package com.letraaletra.api.features.admin.infrastructure.controller;

import com.letraaletra.api.features.admin.application.input.ActivateAccountInput;
import com.letraaletra.api.features.admin.application.input.AuthAdminInput;
import com.letraaletra.api.features.admin.application.input.DeleteAdminInput;
import com.letraaletra.api.features.admin.application.input.FindAdminByEmailInput;
import com.letraaletra.api.features.admin.application.input.ForgotAdminPasswordInput;
import com.letraaletra.api.features.admin.application.input.GetAdminsInput;
import com.letraaletra.api.features.admin.application.input.GetApiInfoInput;
import com.letraaletra.api.features.admin.application.input.GetMyAdminProfileInput;
import com.letraaletra.api.features.admin.application.input.RegisterAdminInput;
import com.letraaletra.api.features.admin.application.input.ResetAdminPasswordInput;
import com.letraaletra.api.features.admin.application.input.UpdateAdminInput;
import com.letraaletra.api.features.admin.application.input.VerifyResetTokenInput;
import com.letraaletra.api.features.admin.application.output.AuthAdminOutput;
import com.letraaletra.api.features.admin.application.output.DeleteAdminOutput;
import com.letraaletra.api.features.admin.application.output.FindAdminByEmailOutput;
import com.letraaletra.api.features.admin.application.output.GetAdminsOutput;
import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;
import com.letraaletra.api.features.admin.application.output.GetMyAdminProfileOutput;
import com.letraaletra.api.features.admin.application.output.RegisterAdminOutput;
import com.letraaletra.api.features.admin.application.output.UpdateAdminOutput;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.ActivateAccountRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.AuthAdminRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.ForgotAdminPasswordRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.RegisterAdminRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.ResetAdminPasswordRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.UpdateAdminRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.request.VerifyResetTokenRequest;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.AuthAdminResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.DeleteAdminResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.FindAdminByEmailResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.RegisterAdminResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.UpdateAdminResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.ActivateAccountMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.AuthAdminMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.DeleteAdminMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.FindAdminByEmailMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.ForgotAdminPasswordMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.GetAdminsMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.GetApiInfoMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.GetMyAdminProfileMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.RegisterAdminMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.ResetAdminPasswordMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.UpdateAdminMapper;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.VerifyResetTokenMapper;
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
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.BadRequestException;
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

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus dos controllers Spring de admin (Register/Auth/GetAdmins/Me/
 * FindByEmail/Update/Delete/Activate/Forgot/Verify/Reset) — um resource por
 * base {@code /admin} (onda 2), evitando a armadilha de template-base da onda 1.
 * Register e Update mantêm o {@code synchronized} dos controllers originais.
 */
@Path("/admin")
@Produces(MediaType.APPLICATION_JSON)
public class AdminResource {

    private static final Set<String> ADMIN_SORTS = Set.of("name", "email", "createdAt");

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RegisterAdminInput, RegisterAdminOutput> registerAdminUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<AuthAdminInput, AuthAdminOutput> authAdminUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetApiInfoInput, GetApiInfoOutput> getApiInfoUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetAdminsInput, GetAdminsOutput> getAdminsUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<GetMyAdminProfileInput, GetMyAdminProfileOutput> getMyAdminProfileUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<FindAdminByEmailInput, FindAdminByEmailOutput> findAdminByEmailUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<UpdateAdminInput, UpdateAdminOutput> updateAdminUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<DeleteAdminInput, DeleteAdminOutput> deleteAdminUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ActivateAccountInput, Void> activateAccountUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ForgotAdminPasswordInput, Void> forgotAdminPasswordUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<VerifyResetTokenInput, Void> verifyResetTokenUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ResetAdminPasswordInput, Void> resetAdminPasswordUseCase;

    @Authenticated
    @Blocking
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public synchronized Response register(@Context RoutingContext context, @Valid RegisterAdminRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RegisterAdminInput input = RegisterAdminMapper.toInput(principal, request);

        RegisterAdminOutput output = registerAdminUseCase.execute(input);

        RegisterAdminResponse dto = RegisterAdminMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @POST
    @Path("/auth")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response auth(@Valid AuthAdminRequest request) {
        AuthAdminInput input = AuthAdminMapper.toInput(request);

        AuthAdminOutput output = authAdminUseCase.execute(input);

        AuthAdminResponse dto = AuthAdminMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    public Response getAdmins(@Context RoutingContext context,
                               @QueryParam("page") Integer page,
                               @QueryParam("size") Integer size,
                               @QueryParam("sort") List<String> sort) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetAdminsInput input = GetAdminsMapper.toInput(
                principal,
                PageQuery.sanitize(page, size, sort, ADMIN_SORTS)
        );

        GetAdminsOutput output = getAdminsUseCase.execute(input);

        PageResponse<?> dto = GetAdminsMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/info")
    public Response getApiInfo(@Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetApiInfoInput input = GetApiInfoMapper.toInput(principal);

        GetApiInfoOutput output = getApiInfoUseCase.execute(input);

        return ApiResponseHandler.success(GetApiInfoMapper.toResponse(output));
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/me")
    public Response getMyProfile(@Context RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        GetMyAdminProfileInput input = GetMyAdminProfileMapper.toInput(principal.auth());

        GetMyAdminProfileOutput output = getMyAdminProfileUseCase.execute(input);

        return ApiResponseHandler.success(GetMyAdminProfileMapper.toResponse(output));
    }

    @Authenticated
    @Blocking
    @GET
    @Path("/email/{email}")
    public Response findByEmail(@Context RoutingContext context,
                                @PathParam("email") @NotBlank String email) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        FindAdminByEmailInput input = FindAdminByEmailMapper.toInput(principal, email);

        FindAdminByEmailOutput output = findAdminByEmailUseCase.execute(input);

        FindAdminByEmailResponse dto = FindAdminByEmailMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @PUT
    @Path("/{adminId}")
    @Consumes(MediaType.APPLICATION_JSON)
    public synchronized Response update(@Context RoutingContext context,
                                        @PathParam("adminId") UUID adminId,
                                        @Valid UpdateAdminRequest request) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        UpdateAdminInput input = UpdateAdminMapper.toInput(principal, adminId, request);

        UpdateAdminOutput output = updateAdminUseCase.execute(input);

        UpdateAdminResponse dto = UpdateAdminMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @DELETE
    @Path("/{adminId}")
    public Response delete(@Context RoutingContext context,
                           @PathParam("adminId") UUID adminId) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        DeleteAdminInput input = DeleteAdminMapper.toInput(principal, adminId);

        DeleteAdminOutput output = deleteAdminUseCase.execute(input);

        DeleteAdminResponse dto = DeleteAdminMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @PATCH
    @Path("/activate")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response activate(@QueryParam("token") String token,
                             @Valid ActivateAccountRequest request) {
        // `@RequestParam String token` obrigatorio no Spring: ausente ->
        // 400 INVALID_REQUEST antes do use case. `@QueryParam` JAX-RS
        // devolve null; sem esta guarda o hash(null) virava 500 (Fase 9).
        if (token == null || token.isBlank()) {
            throw new BadRequestException();
        }
        ActivateAccountInput input = ActivateAccountMapper.toInput(token, request);

        activateAccountUseCase.execute(input);

        // Anomalia do Spring replicada: Void mas 200 com success(null).
        return ApiResponseHandler.success(null);
    }

    @Blocking
    @POST
    @Path("/auth/forgot-password")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response forgotPassword(@Valid ForgotAdminPasswordRequest request) {
        ForgotAdminPasswordInput input = ForgotAdminPasswordMapper.toInput(request);

        forgotAdminPasswordUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Blocking
    @POST
    @Path("/auth/verify-reset-token")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response verifyResetToken(@Valid VerifyResetTokenRequest request) {
        VerifyResetTokenInput input = VerifyResetTokenMapper.toInput(request);

        verifyResetTokenUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Blocking
    @POST
    @Path("/auth/reset-password")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response resetPassword(@Valid ResetAdminPasswordRequest request) {
        ResetAdminPasswordInput input = ResetAdminPasswordMapper.toInput(request);

        resetAdminPasswordUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }
}
