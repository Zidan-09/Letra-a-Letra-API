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
import com.letraaletra.api.features.user.application.input.CreateGuestUserInput;
import com.letraaletra.api.features.user.application.input.IssueSessionInput;
import com.letraaletra.api.features.user.application.output.IssueSessionOutput;
import com.letraaletra.api.features.user.application.output.SignInOutput;
import com.letraaletra.api.features.user.application.port.NicknameService;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.UserFactory;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.security.TokenService;

import java.util.Map;

public class CreateGuestUserUseCase implements UseCase<CreateGuestUserInput, SignInOutput> {
    private static final String SOURCE_DETAIL = "CREATE_GUEST";

    private final TokenService tokenService;
    private final NicknameService nicknameService;
    private final UserRepository userRepository;
    private final BusinessAuditRecorder auditRecorder;
    private final UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase;

    public CreateGuestUserUseCase(
            TokenService tokenService,
            NicknameService nicknameService,
            UserRepository userRepository,
            BusinessAuditRecorder auditRecorder,
            UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase
    ) {
        this.tokenService = tokenService;
        this.nicknameService = nicknameService;
        this.userRepository = userRepository;
        this.auditRecorder = auditRecorder;
        this.issueSessionUseCase = issueSessionUseCase;
    }

    @Override
    public SignInOutput execute(CreateGuestUserInput input) {
        String nickname = nicknameService.get();
        User user = UserFactory.createGuest(nickname);

        userRepository.save(user);

        IssueSessionOutput session = issueSessionUseCase.execute(new IssueSessionInput(user.getUserId()));
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        auditRecorder.record(AuditEvent.builder()
                .category(AuditCategory.ACCOUNT)
                .eventType(AuditEventType.GUEST_ACCOUNT_CREATED)
                .outcome(AuditOutcome.SUCCESS)
                .actor(new AuditActor(AuditActorType.USER, user.getUserId(), null))
                .targetUserId(user.getUserId())
                .resourceType(AuditResourceType.USER)
                .resourceId(user.getUserId().toString())
                .sourceType(AuditSourceType.HTTP)
                .sourceDetail(SOURCE_DETAIL)
                .metadata(Map.of("accountType", user.getAccountType().name()))
                .build());

        return new SignInOutput(user.getUserId(), token, session.refreshToken());
    }
}
