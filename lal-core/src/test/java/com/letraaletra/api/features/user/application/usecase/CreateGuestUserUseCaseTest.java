package com.letraaletra.api.features.user.application.usecase;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.user.application.input.CreateGuestUserInput;
import com.letraaletra.api.features.user.application.input.IssueSessionInput;
import com.letraaletra.api.features.user.application.output.IssueSessionOutput;
import com.letraaletra.api.features.user.application.output.SignInOutput;
import com.letraaletra.api.features.user.application.port.NicknameService;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.security.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CreateGuestUserUseCase Unit Tests")
class CreateGuestUserUseCaseTest {

    @Mock
    private TokenService tokenService;

    @Mock
    private NicknameService nicknameService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BusinessAuditRecorder auditRecorder;

    @Mock
    private UseCase<IssueSessionInput, IssueSessionOutput> issueSessionUseCase;

    @InjectMocks
    private CreateGuestUserUseCase useCase;

    @Captor
    private ArgumentCaptor<User> userCaptor;

    @Captor
    private ArgumentCaptor<AuditEvent> auditCaptor;

    private UUID tokenVersion;

    @BeforeEach
    void setUp() {
        tokenVersion = UUID.randomUUID();
    }

    @Test
    @DisplayName("Deve criar convidado com nickname gerado, persistir, emitir sessão+token e auditar")
    void execute_ShouldCreateGuestAndReturnSignInOutput() {
        when(nicknameService.get()).thenReturn("GuestWolf12ab");
        when(issueSessionUseCase.execute(any(IssueSessionInput.class)))
                .thenReturn(new IssueSessionOutput("refresh-token"));
        when(tokenService.generateUserToken(any(UUID.class), any(UUID.class)))
                .thenReturn("access-token");

        SignInOutput output = useCase.execute(new CreateGuestUserInput());

        verify(userRepository, times(1)).save(userCaptor.capture());
        User saved = userCaptor.getValue();
        assertEquals("GuestWolf12ab", saved.getUsername());
        assertNull(saved.getEmail());
        assertNull(saved.getPasswordHash());
        assertNull(saved.getGoogleId());
        assertTrue(saved.isGuest());
        assertNotNull(saved.getTokenVersion());

        assertEquals(saved.getUserId(), output.id());
        assertEquals("access-token", output.token());
        assertEquals("refresh-token", output.refreshToken());

        verify(auditRecorder, times(1)).record(auditCaptor.capture());
        assertEquals(AuditEventType.GUEST_ACCOUNT_CREATED, auditCaptor.getValue().eventType());
        assertEquals(saved.getUserId(), auditCaptor.getValue().targetUserId());
    }
}
