package com.letraaletra.api.features.admin.infrastructure.config;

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
import com.letraaletra.api.features.admin.application.port.AdminInvitationEmailService;
import com.letraaletra.api.features.admin.application.port.ApiInfoProvider;
import com.letraaletra.api.features.admin.application.port.PasswordResetTokenEmailService;
import com.letraaletra.api.features.admin.application.usecase.ActivateAccountUseCase;
import com.letraaletra.api.features.admin.application.usecase.AuthAdminUseCase;
import com.letraaletra.api.features.admin.application.usecase.DeleteAdminUseCase;
import com.letraaletra.api.features.admin.application.usecase.FindAdminByEmailUseCase;
import com.letraaletra.api.features.admin.application.usecase.ForgotAdminPasswordUseCase;
import com.letraaletra.api.features.admin.application.usecase.GetAdminsUseCase;
import com.letraaletra.api.features.admin.application.usecase.GetApiInfoUseCase;
import com.letraaletra.api.features.admin.application.usecase.GetMyAdminProfileUseCase;
import com.letraaletra.api.features.admin.application.usecase.RegisterAdminUseCase;
import com.letraaletra.api.features.admin.application.usecase.ResetAdminPasswordUseCase;
import com.letraaletra.api.features.admin.application.usecase.UpdateAdminUseCase;
import com.letraaletra.api.features.admin.application.usecase.VerifyResetTokenUseCase;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.admin.domain.repository.AdminResetTokenRepository;
import com.letraaletra.api.features.admin.domain.repository.AdminTokenRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidResetCodeException;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import com.letraaletra.api.shared.domain.service.TokenHashService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

import java.util.Set;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code AdminConfig} Spring (Fase 7, onda 2).
 * Mesmos 11 beans, mesmas dependências e mesmos conjuntos {@code commitOn}.
 */
@ApplicationScoped
public class AdminConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<RegisterAdminInput, RegisterAdminOutput> registerAdminUseCase(
            AdminRepository adminRepository,
            TokenHashService tokenHashService,
            AdminTokenRepository adminTokenRepository,
            AdminInvitationEmailService emailService,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new RegisterAdminUseCase(
                        adminRepository,
                        tokenHashService,
                        adminTokenRepository,
                        emailService,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<AuthAdminInput, AuthAdminOutput> authAdminUseCase(
            AdminRepository adminRepository,
            PasswordService passwordService,
            TokenService tokenService
    ) {
        return new TransactionalUseCase<>(
                new AuthAdminUseCase(
                        adminRepository,
                        passwordService,
                        tokenService
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetMyAdminProfileInput, GetMyAdminProfileOutput> getMyAdminProfileUseCase(
            AdminRepository adminRepository
    ) {
        return new TransactionalUseCase<>(
                new GetMyAdminProfileUseCase(
                        adminRepository
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetApiInfoInput, GetApiInfoOutput> getApiInfoUseCase(
            ApiInfoProvider apiInfoProvider
    ) {
        return new GetApiInfoUseCase(apiInfoProvider);
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetAdminsInput, GetAdminsOutput> getAdminsUseCase(
            AdminRepository adminRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetAdminsUseCase(
                        adminRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindAdminByEmailInput, FindAdminByEmailOutput> findAdminByUsernameUseCase(
            AdminRepository adminRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new FindAdminByEmailUseCase(
                        adminRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<UpdateAdminInput, UpdateAdminOutput> updateAdminUseCase(
            AdminRepository adminRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new UpdateAdminUseCase(
                        adminRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<DeleteAdminInput, DeleteAdminOutput> deleteAdminUseCase(
            AdminRepository adminRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new DeleteAdminUseCase(
                        adminRepository,
                        adminChecker
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ActivateAccountInput, Void> activateAccountUseCase(
            TokenHashService tokenHashService,
            AdminRepository adminRepository,
            AdminTokenRepository adminTokenRepository,
            PasswordService passwordService
    ) {
        return new TransactionalUseCase<>(
                new ActivateAccountUseCase(
                        tokenHashService,
                        adminRepository,
                        adminTokenRepository,
                        passwordService
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ForgotAdminPasswordInput, Void> forgotAdminPasswordUseCase(
            AdminRepository adminRepository,
            TokenHashService tokenHashService,
            AdminResetTokenRepository tokenRepository,
            PasswordResetTokenEmailService emailService
    ) {
        return new TransactionalUseCase<>(
                new ForgotAdminPasswordUseCase(
                        adminRepository,
                        tokenHashService,
                        tokenRepository,
                        emailService
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<VerifyResetTokenInput, Void> verifyResetTokenUseCase(
            AdminRepository adminRepository,
            TokenHashService tokenHashService,
            AdminResetTokenRepository tokenRepository
    ) {
        return new TransactionalUseCase<>(
                new VerifyResetTokenUseCase(
                        adminRepository,
                        tokenHashService,
                        tokenRepository
                ),
                transactions,
                Set.of(InvalidTokenException.class, InvalidResetCodeException.class)
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ResetAdminPasswordInput, Void> resetAdminPasswordUseCase(
            AdminRepository adminRepository,
            TokenHashService tokenHashService,
            PasswordService passwordService,
            AdminResetTokenRepository tokenRepository
    ) {
        return new TransactionalUseCase<>(
                new ResetAdminPasswordUseCase(
                        adminRepository,
                        tokenHashService,
                        passwordService,
                        tokenRepository
                ),
                transactions,
                Set.of(InvalidTokenException.class, InvalidResetCodeException.class)
        );
    }
}
