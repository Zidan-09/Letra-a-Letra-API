package com.letraaletra.api.features.user.infrastructure.config;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.items.domain.repository.ItemLookup;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.reward.application.port.RewardFactory;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.features.user.application.input.AuthInput;
import com.letraaletra.api.features.user.application.input.BanUserInput;
import com.letraaletra.api.features.user.application.input.ChangeNicknameInput;
import com.letraaletra.api.features.user.application.input.CreateGuestUserInput;
import com.letraaletra.api.features.user.application.input.CreateUserInput;
import com.letraaletra.api.features.user.application.input.FindUserByUsernameInput;
import com.letraaletra.api.features.user.application.input.ForgotPasswordInput;
import com.letraaletra.api.features.user.application.input.GetMyProfileInput;
import com.letraaletra.api.features.user.application.input.GetMyTransactionsInput;
import com.letraaletra.api.features.user.application.input.GetUsersInput;
import com.letraaletra.api.features.user.application.input.GrantUserRewardInput;
import com.letraaletra.api.features.user.application.input.IssueSessionInput;
import com.letraaletra.api.features.user.application.input.LinkEmailAccountInput;
import com.letraaletra.api.features.user.application.input.LinkGoogleAccountInput;
import com.letraaletra.api.features.user.application.input.RefreshSessionInput;
import com.letraaletra.api.features.user.application.input.ResetPasswordInput;
import com.letraaletra.api.features.user.application.input.RevokeSessionInput;
import com.letraaletra.api.features.user.application.input.RevokeUserWalletInput;
import com.letraaletra.api.features.user.application.input.SignInInput;
import com.letraaletra.api.features.user.application.input.UnbanUserInput;
import com.letraaletra.api.features.user.application.input.VerifyResetCodeInput;
import com.letraaletra.api.features.user.application.output.ChangeNicknameOutput;
import com.letraaletra.api.features.user.application.output.CreateUserOutput;
import com.letraaletra.api.features.user.application.output.FindUserByUsernameOutput;
import com.letraaletra.api.features.user.application.output.GetMyProfileOutput;
import com.letraaletra.api.features.user.application.output.GetMyTransactionsOutput;
import com.letraaletra.api.features.user.application.output.GetUsersOutput;
import com.letraaletra.api.features.user.application.output.IssueSessionOutput;
import com.letraaletra.api.features.user.application.output.LinkAccountOutput;
import com.letraaletra.api.features.user.application.output.RefreshSessionOutput;
import com.letraaletra.api.features.user.application.output.SignInOutput;
import com.letraaletra.api.features.user.application.port.GoogleTokenService;
import com.letraaletra.api.features.user.application.port.NicknameService;
import com.letraaletra.api.features.user.application.port.PasswordResetCodeEmailService;
import com.letraaletra.api.features.user.application.port.RefreshTokenGenerator;
import com.letraaletra.api.features.user.application.port.ResetCodeService;
import com.letraaletra.api.features.user.application.port.UserEquippedItemsProvider;
import com.letraaletra.api.features.user.application.usecase.AuthUserUseCase;
import com.letraaletra.api.features.user.application.usecase.BanUserUseCase;
import com.letraaletra.api.features.user.application.usecase.ChangeNicknameUseCase;
import com.letraaletra.api.features.user.application.usecase.CreateGuestUserUseCase;
import com.letraaletra.api.features.user.application.usecase.CreateUserUseCase;
import com.letraaletra.api.features.user.application.usecase.FindUserByUsernameUseCase;
import com.letraaletra.api.features.user.application.usecase.ForgotPasswordUseCase;
import com.letraaletra.api.features.user.application.usecase.GetMyProfileUseCase;
import com.letraaletra.api.features.user.application.usecase.GetMyTransactionsUseCase;
import com.letraaletra.api.features.user.application.usecase.GetUsersUseCase;
import com.letraaletra.api.features.user.application.usecase.GoogleAuthUseCase;
import com.letraaletra.api.features.user.application.usecase.GrantUserRewardUseCase;
import com.letraaletra.api.features.user.application.usecase.IssueSessionUseCase;
import com.letraaletra.api.features.user.application.usecase.LinkEmailAccountUseCase;
import com.letraaletra.api.features.user.application.usecase.LinkGoogleAccountUseCase;
import com.letraaletra.api.features.user.application.usecase.RefreshSessionUseCase;
import com.letraaletra.api.features.user.application.usecase.ResetPasswordUseCase;
import com.letraaletra.api.features.user.application.usecase.RevokeSessionUseCase;
import com.letraaletra.api.features.user.application.usecase.RevokeUserWalletUseCase;
import com.letraaletra.api.features.user.application.usecase.UnbanUserUseCase;
import com.letraaletra.api.features.user.application.usecase.VerifyResetCodeUseCase;
import com.letraaletra.api.features.user.domain.ban.exception.UserBannedFromGameException;
import com.letraaletra.api.features.user.domain.ban.repository.BanHistoryRepository;
import com.letraaletra.api.features.user.domain.exception.AccountNotGuestException;
import com.letraaletra.api.features.user.domain.exception.EmailAlreadyInUseException;
import com.letraaletra.api.features.user.domain.exception.GoogleAlreadyInUseException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.user.domain.reset.repository.ResetCodeRepository;
import com.letraaletra.api.features.user.domain.session.repository.UserSessionRepository;
import com.letraaletra.api.features.user.infrastructure.cache.CachedGetMyProfileUseCase;
import com.letraaletra.api.features.user.infrastructure.cache.CachedGetMyTransactionsUseCase;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.port.WsSessionCloser;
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
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Set;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code UserConfig} Spring:
 * mesmos UseCases embrulhados em {@link TransactionalUseCase} com os
 * mesmos conjuntos noRollback. O bean de transaction
 * ({@code getTransactionsUseCase}) foi para {@code TransactionConfig}
 * (pertence a feature transaction, onda 2).
 */
@ApplicationScoped
public class UserConfig {

    @Inject
    TransactionalExecutorService transactions;

    @ConfigProperty(name = "app.security.refresh.expiration")
    long refreshExpirationMillis;

    @ConfigProperty(name = "app.security.refresh.recovery-window")
    long recoveryWindowMillis;

    @Produces
    @ApplicationScoped
    public UseCase<CreateGuestUserInput, SignInOutput> createGuestUserUseCase(
            TokenService tokenService,
            NicknameService nicknameService,
            UserRepository userRepository,
            BusinessAuditRecorder auditRecorder,
            UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase
    ) {
        return new TransactionalUseCase<>(
                new CreateGuestUserUseCase(
                        tokenService,
                        nicknameService,
                        userRepository,
                        auditRecorder,
                        issueSessionUseCase
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<LinkEmailAccountInput, LinkAccountOutput> linkEmailAccountUseCase(
            UserRepository userRepository,
            PasswordService passwordService,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new LinkEmailAccountUseCase(
                        userRepository,
                        passwordService,
                        auditRecorder
                ),
                transactions,
                Set.of(AccountNotGuestException.class, EmailAlreadyInUseException.class)
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<LinkGoogleAccountInput, LinkAccountOutput> linkGoogleAccountUseCase(
            UserRepository userRepository,
            GoogleTokenService googleTokenService,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new LinkGoogleAccountUseCase(
                        userRepository,
                        googleTokenService,
                        auditRecorder
                ),
                transactions,
                Set.of(AccountNotGuestException.class, GoogleAlreadyInUseException.class,
                        EmailAlreadyInUseException.class)
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<CreateUserInput, CreateUserOutput> createUserUseCase(
            UserRepository userRepository,
            PasswordService passwordService,
            NicknameService nicknameService
    ) {
        return new TransactionalUseCase<>(
                new CreateUserUseCase(userRepository, passwordService, nicknameService),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<AuthInput, SignInOutput> authUseCase(
            TokenService tokenService,
            NicknameService nicknameService,
            UserRepository userRepository,
            GoogleTokenService googleTokenService,
            UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase
    ) {
        return new TransactionalUseCase<>(
                new GoogleAuthUseCase(
                        tokenService,
                        nicknameService,
                        userRepository,
                        googleTokenService,
                        issueSessionUseCase
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ChangeNicknameInput, ChangeNicknameOutput> setNicknameUseCase(
            UserRepository userRepository,
            ItemLookup itemLookup,
            InventoryRepository inventoryRepository,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new ChangeNicknameUseCase(
                        userRepository,
                        itemLookup,
                        inventoryRepository,
                        auditRecorder
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<SignInInput, SignInOutput> signInUseCase(
            UserRepository userRepository,
            PasswordService passwordService,
            TokenService tokenService,
            UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase
    ) {
        return new TransactionalUseCase<>(
                new AuthUserUseCase(
                        userRepository,
                        passwordService,
                        tokenService,
                        issueSessionUseCase
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase(
            UserSessionRepository sessionRepository,
            RefreshTokenGenerator refreshTokenGenerator,
            TokenHashService tokenHashService
    ) {
        return new TransactionalUseCase<>(
                new IssueSessionUseCase(
                        sessionRepository,
                        refreshTokenGenerator,
                        tokenHashService,
                        refreshExpirationMillis
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RefreshSessionInput, RefreshSessionOutput> refreshSessionUseCase(
            UserSessionRepository sessionRepository,
            UserRepository userRepository,
            TokenHashService tokenHashService,
            RefreshTokenGenerator refreshTokenGenerator,
            TokenService tokenService
    ) {
        return new TransactionalUseCase<>(
                new RefreshSessionUseCase(
                        sessionRepository,
                        userRepository,
                        tokenHashService,
                        refreshTokenGenerator,
                        tokenService,
                        refreshExpirationMillis,
                        recoveryWindowMillis
                ),
                transactions,
                Set.of(InvalidTokenException.class, UserBannedFromGameException.class)
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RevokeSessionInput, Void> revokeSessionUseCase(
            UserSessionRepository sessionRepository,
            WsSessionCloser wsSessionCloser
    ) {
        return new TransactionalUseCase<>(
                new RevokeSessionUseCase(sessionRepository, wsSessionCloser),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetMyProfileInput, GetMyProfileOutput> getMyProfileUseCase(
            UserRepository userRepository,
            UserEquippedItemsProvider equippedItemsProvider,
            CachePort cache
    ) {
        return new CachedGetMyProfileUseCase(
                new TransactionalUseCase<>(
                        new GetMyProfileUseCase(userRepository, equippedItemsProvider),
                        transactions
                ),
                cache
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetUsersInput, GetUsersOutput> getUsersUseCase(
            UserRepository userRepository,
            UserEquippedItemsProvider equippedItemsProvider
    ) {
        return new TransactionalUseCase<>(
                new GetUsersUseCase(userRepository, equippedItemsProvider),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindUserByUsernameInput, FindUserByUsernameOutput> findUserByUsernameUseCase(
            UserRepository userRepository,
            UserEquippedItemsProvider equippedItemsProvider
    ) {
        return new TransactionalUseCase<>(
                new FindUserByUsernameUseCase(userRepository, equippedItemsProvider),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetMyTransactionsInput, GetMyTransactionsOutput> getMyTransactionsUseCase(
            TransactionRepository transactionRepository,
            CachePort cache
    ) {
        return new CachedGetMyTransactionsUseCase(
                new TransactionalUseCase<>(
                        new GetMyTransactionsUseCase(transactionRepository),
                        transactions
                ),
                cache
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ForgotPasswordInput, Void> forgotPasswordUseCase(
            UserRepository userRepository,
            TokenHashService tokenHashService,
            ResetCodeRepository resetCodeRepository,
            ResetCodeService resetCodeService,
            PasswordResetCodeEmailService emailService
    ) {
        return new TransactionalUseCase<>(
                new ForgotPasswordUseCase(
                        userRepository,
                        tokenHashService,
                        resetCodeRepository,
                        resetCodeService,
                        emailService
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<VerifyResetCodeInput, Void> verifyResetCodeUseCase(
            UserRepository userRepository,
            ResetCodeRepository resetCodeRepository,
            TokenHashService tokenHashService
    ) {
        return new TransactionalUseCase<>(
                new VerifyResetCodeUseCase(userRepository, resetCodeRepository, tokenHashService),
                transactions,
                Set.of(InvalidTokenException.class, InvalidResetCodeException.class)
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ResetPasswordInput, Void> resetPasswordUseCase(
            UserRepository userRepository,
            TokenHashService tokenHashService,
            PasswordService passwordService,
            ResetCodeRepository resetCodeRepository,
            UserSessionRepository sessionRepository,
            WsSessionCloser wsSessionCloser
    ) {
        return new TransactionalUseCase<>(
                new ResetPasswordUseCase(
                        userRepository,
                        tokenHashService,
                        passwordService,
                        resetCodeRepository,
                        sessionRepository,
                        wsSessionCloser
                ),
                transactions,
                Set.of(InvalidTokenException.class, InvalidResetCodeException.class)
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<BanUserInput, Void> banUserUseCase(
            UserRepository userRepository,
            BanHistoryRepository banHistoryRepository,
            AdminChecker adminChecker,
            UserSessionRepository sessionRepository,
            WsSessionCloser wsSessionCloser
    ) {
        return new TransactionalUseCase<>(
                new BanUserUseCase(
                        userRepository,
                        banHistoryRepository,
                        adminChecker,
                        sessionRepository,
                        wsSessionCloser
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<UnbanUserInput, Void> unbanUserUseCase(
            UserRepository userRepository,
            BanHistoryRepository banHistoryRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new UnbanUserUseCase(userRepository, banHistoryRepository, adminChecker),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GrantUserRewardInput, Void> grantUserRewardUseCase(
            UserRepository userRepository,
            TransactionRepository transactionRepository,
            AdminChecker adminChecker,
            RewardFactory rewardFactory,
            ItemRepository itemRepository,
            InventoryRepository inventoryRepository,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new GrantUserRewardUseCase(
                        userRepository,
                        transactionRepository,
                        adminChecker,
                        rewardFactory,
                        itemRepository,
                        inventoryRepository,
                        auditRecorder
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RevokeUserWalletInput, Void> revokeUserWalletUseCase(
            UserRepository userRepository,
            TransactionRepository transactionRepository,
            AdminChecker adminChecker,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new RevokeUserWalletUseCase(
                        userRepository,
                        transactionRepository,
                        adminChecker,
                        auditRecorder
                ),
                transactions
        );
    }
}
