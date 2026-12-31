package com.letraaletra.api.features.user.application.usecase;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditActor;
import com.letraaletra.api.features.audit.domain.AuditActorType;
import com.letraaletra.api.features.audit.domain.AuditCategory;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.audit.domain.AuditOutcome;
import com.letraaletra.api.features.audit.domain.AuditResourceType;
import com.letraaletra.api.features.audit.domain.AuditSourceType;
import com.letraaletra.api.features.user.application.input.LinkEmailAccountInput;
import com.letraaletra.api.features.user.application.output.LinkAccountOutput;
import com.letraaletra.api.features.user.domain.AccountType;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.exception.UserBannedFromGameException;
import com.letraaletra.api.features.user.domain.exception.AccountNotGuestException;
import com.letraaletra.api.features.user.domain.exception.EmailAlreadyInUseException;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.security.PasswordService;

import java.util.Map;
import java.util.UUID;

public class LinkEmailAccountUseCase implements UseCase<LinkEmailAccountInput, LinkAccountOutput> {
    private static final String SOURCE_DETAIL = "LINK_EMAIL";
    private static final String METHOD = "EMAIL_PASSWORD";

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final BusinessAuditRecorder auditRecorder;

    public LinkEmailAccountUseCase(
            UserRepository userRepository,
            PasswordService passwordService,
            BusinessAuditRecorder auditRecorder
    ) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public LinkAccountOutput execute(LinkEmailAccountInput input) {
        User user = userRepository.findByIdForUpdate(input.userId())
                .orElseThrow(UserNotFoundException::new);

        if (user.isBanned()) {
            throw new UserBannedFromGameException();
        }

        if (!user.isGuest()) {
            deny(input.userId(), "ACCOUNT_NOT_GUEST");
            throw new AccountNotGuestException();
        }

        if (userRepository.existsByEmail(input.email())) {
            deny(input.userId(), "EMAIL_ALREADY_IN_USE");
            throw new EmailAlreadyInUseException();
        }

        String passwordHash = passwordService.hash(input.password());

        boolean linked = userRepository.linkEmailPassword(input.userId(), input.email(), passwordHash);
        if (!linked) {
            deny(input.userId(), "ACCOUNT_NOT_GUEST");
            throw new AccountNotGuestException();
        }

        auditRecorder.record(AuditEvent.builder()
                .category(AuditCategory.ACCOUNT)
                .eventType(AuditEventType.ACCOUNT_LINKED)
                .outcome(AuditOutcome.SUCCESS)
                .actor(new AuditActor(AuditActorType.USER, input.userId(), null))
                .targetUserId(input.userId())
                .resourceType(AuditResourceType.USER)
                .resourceId(input.userId().toString())
                .sourceType(AuditSourceType.HTTP)
                .sourceDetail(SOURCE_DETAIL)
                .metadata(Map.of("method", METHOD, "accountType", AccountType.EMAIL_PASSWORD.name()))
                .build());

        return new LinkAccountOutput(AccountType.EMAIL_PASSWORD, input.email());
    }

    private void deny(UUID userId, String reason) {
        auditRecorder.recordFailure(AuditEvent.builder()
                .category(AuditCategory.ACCOUNT)
                .eventType(AuditEventType.ACCOUNT_LINK_DENIED)
                .outcome(AuditOutcome.FAILURE)
                .failureReason(reason)
                .actor(new AuditActor(AuditActorType.USER, userId, null))
                .targetUserId(userId)
                .resourceType(AuditResourceType.USER)
                .resourceId(userId.toString())
                .sourceType(AuditSourceType.HTTP)
                .sourceDetail(SOURCE_DETAIL)
                .metadata(Map.of("method", METHOD, "reason", reason))
                .build());
    }
}
