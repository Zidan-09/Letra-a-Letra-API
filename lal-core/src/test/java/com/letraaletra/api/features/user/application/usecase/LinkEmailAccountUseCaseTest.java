package com.letraaletra.api.features.user.application.usecase;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.user.application.input.LinkEmailAccountInput;
import com.letraaletra.api.features.user.application.output.LinkAccountOutput;
import com.letraaletra.api.features.user.domain.AccountType;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.exception.UserBannedFromGameException;
import com.letraaletra.api.features.user.domain.exception.AccountNotGuestException;
import com.letraaletra.api.features.user.domain.exception.EmailAlreadyInUseException;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("LinkEmailAccountUseCase Unit Tests")
class LinkEmailAccountUseCaseTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordService passwordService;

    @Mock
    private BusinessAuditRecorder auditRecorder;

    @InjectMocks
    private LinkEmailAccountUseCase useCase;

    @Captor
    private ArgumentCaptor<AuditEvent> auditCaptor;

    private UUID userId;
    private String email;
    private String password;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        email = "guest.player@test.com";
        password = "secret123";
    }

    @Nested
    @DisplayName("Sucesso")
    class Success {

        @Test
        @DisplayName("Convidado vincula email+senha: hash aplicado, UPDATE condicional e auditoria de sucesso")
        void execute_WhenGuest_ShouldLinkAndAudit() {
            User guest = User.restore(userId, "GuestOne", null, null, UUID.randomUUID(), null,
                    null, null, null, null, null, null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest));
            when(userRepository.existsByEmail(email)).thenReturn(false);
            when(passwordService.hash(password)).thenReturn("bcrypt-hash");
            when(userRepository.linkEmailPassword(userId, email, "bcrypt-hash")).thenReturn(true);

            LinkAccountOutput output = useCase.execute(new LinkEmailAccountInput(userId, email, password));

            assertEquals(AccountType.EMAIL_PASSWORD, output.accountType());
            assertEquals(email, output.email());
            verify(userRepository, times(1)).linkEmailPassword(userId, email, "bcrypt-hash");
            verify(userRepository, never()).save(any(User.class));

            verify(auditRecorder, times(1)).record(auditCaptor.capture());
            assertEquals(AuditEventType.ACCOUNT_LINKED, auditCaptor.getValue().eventType());
        }
    }

    @Nested
    @DisplayName("Negativas auditadas")
    class Denied {

        @Test
        @DisplayName("Conta permanente (email) recebe 409 e auditoria de negação, sem escrita")
        void execute_WhenEmailAccount_ShouldDeny() {
            User permanent = User.restore(userId, "PlayerOne", "old@test.com", "hash", UUID.randomUUID(),
                    null, null, null, null, null, null, null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(permanent));

            assertThrows(AccountNotGuestException.class,
                    () -> useCase.execute(new LinkEmailAccountInput(userId, email, password)));

            verify(auditRecorder, times(1)).recordFailure(auditCaptor.capture());
            assertEquals(AuditEventType.ACCOUNT_LINK_DENIED, auditCaptor.getValue().eventType());
            verify(userRepository, never()).linkEmailPassword(any(UUID.class), anyString(), anyString());
            verify(passwordService, never()).hash(anyString());
        }

        @Test
        @DisplayName("Conta Google recebe 409 ao tentar vincular email")
        void execute_WhenGoogleAccount_ShouldDeny() {
            User google = User.restore(userId, "Gamer", "g@test.com", null, UUID.randomUUID(),
                    "gid-1", null, null, null, null, null, null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(google));

            assertThrows(AccountNotGuestException.class,
                    () -> useCase.execute(new LinkEmailAccountInput(userId, email, password)));

            verify(userRepository, never()).linkEmailPassword(any(UUID.class), anyString(), anyString());
        }

        @Test
        @DisplayName("Email já cadastrado lança EmailAlreadyInUseException com auditoria de negação")
        void execute_WhenEmailTaken_ShouldThrowEmailAlreadyInUse() {
            User guest = User.restore(userId, "GuestOne", null, null, UUID.randomUUID(), null,
                    null, null, null, null, null, null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest));
            when(userRepository.existsByEmail(email)).thenReturn(true);

            assertThrows(EmailAlreadyInUseException.class,
                    () -> useCase.execute(new LinkEmailAccountInput(userId, email, password)));

            verify(auditRecorder, times(1)).recordFailure(any());
            verify(userRepository, never()).linkEmailPassword(any(UUID.class), anyString(), anyString());
        }

        @Test
        @DisplayName("Corrida perdida (UPDATE retorna false) vira AccountNotGuestException")
        void execute_WhenConditionalUpdateLosesRace_ShouldDeny() {
            User guest = User.restore(userId, "GuestOne", null, null, UUID.randomUUID(), null,
                    null, null, null, null, null, null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest));
            when(userRepository.existsByEmail(email)).thenReturn(false);
            when(passwordService.hash(password)).thenReturn("bcrypt-hash");
            when(userRepository.linkEmailPassword(eq(userId), eq(email), eq("bcrypt-hash"))).thenReturn(false);

            assertThrows(AccountNotGuestException.class,
                    () -> useCase.execute(new LinkEmailAccountInput(userId, email, password)));

            verify(auditRecorder, times(1)).recordFailure(any());
        }
    }

    @Nested
    @DisplayName("Falhas de pré-condição")
    class Preconditions {

        @Test
        @DisplayName("Usuário inexistente lança UserNotFoundException")
        void execute_WhenUserMissing_ShouldThrowNotFound() {
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.empty());

            assertThrows(UserNotFoundException.class,
                    () -> useCase.execute(new LinkEmailAccountInput(userId, email, password)));
        }

        @Test
        @DisplayName("Usuário banido lança UserBannedFromGameException sem escrita")
        void execute_WhenBanned_ShouldThrowForbidden() {
            User guest = User.restore(userId, "GuestOne", null, null, UUID.randomUUID(), null,
                    null, null, null, null, null, null);
            guest.ban(null, "abuse");

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest));

            assertThrows(UserBannedFromGameException.class,
                    () -> useCase.execute(new LinkEmailAccountInput(userId, email, password)));

            verify(userRepository, never()).linkEmailPassword(any(UUID.class), anyString(), anyString());
        }
    }
}
