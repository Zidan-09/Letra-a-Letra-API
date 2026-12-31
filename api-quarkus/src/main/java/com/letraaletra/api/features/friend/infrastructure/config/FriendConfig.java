package com.letraaletra.api.features.friend.infrastructure.config;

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
import com.letraaletra.api.features.friend.application.port.FriendNotifier;
import com.letraaletra.api.features.friend.application.usecase.AcceptFriendRequestUseCase;
import com.letraaletra.api.features.friend.application.usecase.CancelFriendRequestUseCase;
import com.letraaletra.api.features.friend.application.usecase.GetFriendListUseCase;
import com.letraaletra.api.features.friend.application.usecase.GetFriendPendingRequestsUseCase;
import com.letraaletra.api.features.friend.application.usecase.GetSentPendingRequestsUseCase;
import com.letraaletra.api.features.friend.application.usecase.RejectFriendRequestUseCase;
import com.letraaletra.api.features.friend.application.usecase.RemoveFriendUseCase;
import com.letraaletra.api.features.friend.application.usecase.SendFriendRequestUseCase;
import com.letraaletra.api.features.friend.domain.repository.FriendRepository;
import com.letraaletra.api.features.friend.infrastructure.cache.CachedGetFriendListUseCase;
import com.letraaletra.api.features.friend.infrastructure.cache.CachedGetFriendPendingRequestsUseCase;
import com.letraaletra.api.features.friend.infrastructure.cache.CachedGetSentPendingRequestsUseCase;
import com.letraaletra.api.features.user.application.port.UserEquippedItemsProvider;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code FriendConfig} Spring (Fase 7, onda 3).
 * Mesmos 8 beans, mesmas dependências.
 */
@ApplicationScoped
public class FriendConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<SendFriendRequestInput, SendFriendRequestOutput> addFriendUseCase(
            FriendRepository friendRepository,
            UserRepository userRepository,
            FriendNotifier notifier
    ) {
        return new TransactionalUseCase<>(
                new SendFriendRequestUseCase(
                        friendRepository,
                        userRepository,
                        notifier
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<AcceptFriendRequestInput, Void> acceptFriendRequestUseCase(
            FriendRepository friendRepository,
            FriendNotifier notifier
    ) {
        return new TransactionalUseCase<>(
                new AcceptFriendRequestUseCase(
                        friendRepository,
                        notifier
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RejectFriendRequestInput, Void> rejectFriendRequestUseCase(
            FriendRepository friendRepository,
            FriendNotifier notifier
    ) {
        return new TransactionalUseCase<>(
                new RejectFriendRequestUseCase(
                        friendRepository,
                        notifier
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetFriendListInput, GetFriendListOutput> getFriendListUseCase(
            FriendRepository friendRepository,
            UserRepository userRepository,
            UserEquippedItemsProvider equippedItemsProvider,
            CachePort cache
    ) {
        return new CachedGetFriendListUseCase(
                new TransactionalUseCase<>(
                        new GetFriendListUseCase(
                                friendRepository,
                                userRepository,
                                equippedItemsProvider
                        ),
                        transactions
                ),
                cache
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<RemoveFriendInput, Void> removeFriendUseCase(
            FriendRepository friendRepository,
            FriendNotifier notifier
    ) {
        return new TransactionalUseCase<>(
                new RemoveFriendUseCase(
                        friendRepository,
                        notifier
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<CancelFriendRequestInput, Void> cancelFriendRequestUseCase(
            FriendRepository friendRepository,
            FriendNotifier notifier
    ) {
        return new TransactionalUseCase<>(
                new CancelFriendRequestUseCase(
                        friendRepository,
                        notifier
                ),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetFriendPendingRequestsInput, GetFriendPendingRequestsOutput> getFriendPendingRequestsUseCase(
            FriendRepository friendRepository,
            UserRepository userRepository,
            UserEquippedItemsProvider equippedItemsProvider,
            CachePort cache
    ) {
        return new CachedGetFriendPendingRequestsUseCase(
                new TransactionalUseCase<>(
                        new GetFriendPendingRequestsUseCase(
                                friendRepository,
                                userRepository,
                                equippedItemsProvider
                        ),
                        transactions
                ),
                cache
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetSentPendingRequestsInput, GetSentPendingRequestsOutput> getSentPendingRequestsUseCase(
            FriendRepository friendRepository,
            UserRepository userRepository,
            CachePort cache
    ) {
        return new CachedGetSentPendingRequestsUseCase(
                new TransactionalUseCase<>(
                        new GetSentPendingRequestsUseCase(
                                friendRepository,
                                userRepository
                        ),
                        transactions
                ),
                cache
        );
    }
}
