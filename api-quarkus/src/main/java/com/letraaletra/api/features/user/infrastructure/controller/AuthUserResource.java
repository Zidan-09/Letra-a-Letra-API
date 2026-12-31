package com.letraaletra.api.features.user.infrastructure.controller;

import com.letraaletra.api.features.user.application.input.AuthInput;
import com.letraaletra.api.features.user.application.input.CreateGuestUserInput;
import com.letraaletra.api.features.user.application.input.ForgotPasswordInput;
import com.letraaletra.api.features.user.application.input.RefreshSessionInput;
import com.letraaletra.api.features.user.application.input.ResetPasswordInput;
import com.letraaletra.api.features.user.application.input.RevokeSessionInput;
import com.letraaletra.api.features.user.application.input.SignInInput;
import com.letraaletra.api.features.user.application.input.VerifyResetCodeInput;
import com.letraaletra.api.features.user.application.output.RefreshSessionOutput;
import com.letraaletra.api.features.user.application.output.SignInOutput;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.AuthUserRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.ForgotPasswordRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.GoogleAuthRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.RefreshSessionRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.ResetPasswordRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.VerifyResetCodeRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.response.AuthUserResponse;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.AuthUserMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.ForgotPasswordMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.GoogleAuthMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.LinkAccountMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.RefreshSessionMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.ResetPasswordMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.VerifyResetCodeMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor;
import com.letraaletra.api.shared.infrastructure.presentation.dto.handlers.ApiResponseHandler;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Port Quarkus dos controllers Spring {@code AuthUserController},
 * {@code GoogleAuthController}, {@code RefreshSessionController},
 * {@code LogoutController}, {@code ForgotPasswordController},
 * {@code VerifyResetCodeController} e {@code ResetPasswordController}.
 */
@Path("/user/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthUserResource {

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<SignInInput, SignInOutput> signInUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<AuthInput, SignInOutput> authUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CreateGuestUserInput, SignInOutput> createGuestUserUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RefreshSessionInput, RefreshSessionOutput> refreshSessionUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<RevokeSessionInput, Void> revokeSessionUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ForgotPasswordInput, Void> forgotPasswordUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<VerifyResetCodeInput, Void> verifyResetCodeUseCase;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<ResetPasswordInput, Void> resetPasswordUseCase;

    @Blocking
    @POST
    public Response auth(@Valid AuthUserRequest request) {
        SignInInput input = AuthUserMapper.toInput(request);

        SignInOutput output = signInUseCase.execute(input);

        AuthUserResponse dto = AuthUserMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @POST
    @Path("/guest")
    public Response guest() {
        CreateGuestUserInput input = LinkAccountMapper.toCreateGuestInput();

        SignInOutput output = createGuestUserUseCase.execute(input);

        AuthUserResponse dto = AuthUserMapper.toResponse(output);

        return ApiResponseHandler.success(dto, 201);
    }

    @Blocking
    @POST
    @Path("/google")
    public Response googleAuth(@Valid GoogleAuthRequest request) {
        AuthInput input = GoogleAuthMapper.toInput(request);

        SignInOutput output = authUseCase.execute(input);

        AuthUserResponse dto = AuthUserMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Blocking
    @POST
    @Path("/refresh")
    public Response refresh(@Valid RefreshSessionRequest request) {
        RefreshSessionInput input = RefreshSessionMapper.toInput(request);

        RefreshSessionOutput output = refreshSessionUseCase.execute(input);

        AuthUserResponse dto = RefreshSessionMapper.toResponse(output);

        return ApiResponseHandler.success(dto);
    }

    @Authenticated
    @Blocking
    @POST
    @Path("/logout")
    public Response logout(@jakarta.ws.rs.core.Context io.vertx.ext.web.RoutingContext context) {
        AuthenticatedUser principal = JwtPrincipalIdentityAccessor.current(context);

        RevokeSessionInput input = RefreshSessionMapper.toLogoutInput(principal);

        revokeSessionUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Blocking
    @POST
    @Path("/forgot-password")
    public Response forgotPassword(@Valid ForgotPasswordRequest request) {
        ForgotPasswordInput input = ForgotPasswordMapper.toInput(request);

        forgotPasswordUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Blocking
    @POST
    @Path("/verify-reset-code")
    public Response verifyResetCode(@Valid VerifyResetCodeRequest request) {
        VerifyResetCodeInput input = VerifyResetCodeMapper.toInput(request);

        verifyResetCodeUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }

    @Blocking
    @POST
    @Path("/reset-password")
    public Response resetPassword(@Valid ResetPasswordRequest request) {
        ResetPasswordInput input = ResetPasswordMapper.toInput(request);

        resetPasswordUseCase.execute(input);

        return ApiResponseHandler.noContent();
    }
}
