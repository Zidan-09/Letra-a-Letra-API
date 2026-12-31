package com.letraaletra.api.features.user.application.usecase;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.audit.domain.AuditEvent;
import com.letraaletra.api.features.audit.domain.AuditEventType;
import com.letraaletra.api.features.user.application.input.LinkGoogleAccountInput;
import com.letraaletra.api.features.user.application.output.GoogleAuthData;
import com.letraaletra.api.features.user.application.output.LinkAccountOutput;
import com.letraaletra.api.features.user.application.port.GoogleTokenService;
import com.letraaletra.api.features.user.domain.AccountType;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.exception.UserBannedFromGameException;
import com.letraaletra.api.features.user.domain.exception.AccountNotGuestException;
import com.letraaletra.api.features.user.domain.exception.EmailAlreadyInUseException;
import com.letraaletra.api.features.user.domain.exception.GoogleAlreadyInUseException;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("LinkGoogleAccountUseCase Unit Tests")
class LinkGoogleAccountUseCaseTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private GoogleTokenService googleTokenService;

    @Mock
    private BusinessAuditRecorder auditRecorder;

    @InjectMocks
    private LinkGoogleAccountUseCase useCase;

    @Captor
    private ArgumentCaptor<AuditEvent> auditCaptor;

    private UUID userId;
    private String token;
    private GoogleAuthData payload;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        token = "google-id-token";
        payload = new GoogleAuthData("player@gmail.com", "google-sub-1", true);
    }

    private User guest() {
        return User.restore(userId, "GuestOne", null, null, UUID.randomUUID(), null,
                null, null, null, null, null, null);
    }

    @Nested
    @DisplayName("Sucesso")
    class Success {

        @Test
        @DisplayName("Convidado vincula Google verificado: UPDATE condicional e auditoria de sucesso")
        void execute_WhenGuestAndVerifiedEmail_ShouldLinkAndAudit() {
            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest()));
            when(userRepository.findByGoogleId("google-sub-1")).thenReturn(Optional.empty());
            when(userRepository.existsByEmail("player@gmail.com")).thenReturn(false);
            when(userRepository.linkGoogle(userId, "player@gmail.com", "google-sub-1")).thenReturn(true);

            LinkAccountOutput output = useCase.execute(new LinkGoogleAccountInput(userId, token));

            assertEquals(AccountType.GOOGLE, output.accountType());
            assertEquals("player@gmail.com", output.email());
            verify(userRepository, times(1)).linkGoogle(userId, "player@gmail.com", "google-sub-1");
            verify(auditRecorder, times(1)).record(auditCaptor.capture());
            assertEquals(AuditEventType.ACCOUNT_LINKED, auditCaptor.getValue().eventType());
        }
    }

    @Nested
    @DisplayName("Negativas auditadas")
    class Denied {

        @Test
        @DisplayName("Conta permanente lança AccountNotGuestException com auditoria, sem escrita")
        void execute_WhenPermanent_ShouldDeny() {
            User permanent = User.restore(userId, "PlayerOne", "old@test.com", "hash", UUID.randomUUID(),
                    null, null, null, null, null, null, null);

            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(permanent));

            assertThrows(AccountNotGuestException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));

            verify(auditRecorder, times(1)).recordFailure(auditCaptor.capture());
            assertEquals(AuditEventType.ACCOUNT_LINK_DENIED, auditCaptor.getValue().eventType());
            verify(userRepository, never()).linkGoogle(any(UUID.class), anyString(), anyString());
        }

        @Test
        @DisplayName("googleId de outro usuário lança GoogleAlreadyInUseException")
        void execute_WhenGoogleIdTaken_ShouldThrow() {
            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest()));
            when(userRepository.findByGoogleId("google-sub-1")).thenReturn(Optional.of(guest()));

            assertThrows(GoogleAlreadyInUseException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));

            verify(auditRecorder, times(1)).recordFailure(any());
            verify(userRepository, never()).linkGoogle(any(UUID.class), anyString(), anyString());
        }

        @Test
        @DisplayName("Email do Google ocupado por conta local lança EmailAlreadyInUseException")
        void execute_WhenEmailTaken_ShouldThrow() {
            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest()));
            when(userRepository.findByGoogleId("google-sub-1")).thenReturn(Optional.empty());
            when(userRepository.existsByEmail("player@gmail.com")).thenReturn(true);

            assertThrows(EmailAlreadyInUseException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));

            verify(auditRecorder, times(1)).recordFailure(any());
        }

        @Test
        @DisplayName("Corrida perdida (UPDATE retorna false) vira AccountNotGuestException")
        void execute_WhenConditionalUpdateLosesRace_ShouldDeny() {
            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest()));
            when(userRepository.findByGoogleId("google-sub-1")).thenReturn(Optional.empty());
            when(userRepository.existsByEmail("player@gmail.com")).thenReturn(false);
            when(userRepository.linkGoogle(userId, "player@gmail.com", "google-sub-1")).thenReturn(false);

            assertThrows(AccountNotGuestException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));

            verify(auditRecorder, times(1)).recordFailure(any());
        }
    }

    @Nested
    @DisplayName("Falhas de pré-condição")
    class Preconditions {

        @Test
        @DisplayName("emailVerified=false lança InvalidTokenException sem tocar o repositório")
        void execute_WhenEmailNotVerified_ShouldThrowInvalidToken() {
            GoogleAuthData unverified = new GoogleAuthData("player@gmail.com", "google-sub-1", false);
            when(googleTokenService.verify(token)).thenReturn(unverified);

            assertThrows(InvalidTokenException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));

            verify(userRepository, never()).findByIdForUpdate(any());
            verify(userRepository, never()).linkGoogle(any(UUID.class), anyString(), anyString());
        }

        @Test
        @DisplayName("IdToken inválido propaga InvalidTokenException do GoogleTokenService")
        void execute_WhenTokenInvalid_ShouldPropagate() {
            org.mockito.Mockito.doThrow(new InvalidTokenException())
                    .when(googleTokenService).verify(token);

            assertThrows(InvalidTokenException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));
        }

        @Test
        @DisplayName("Usuário inexistente lança UserNotFoundException")
        void execute_WhenUserMissing_ShouldThrowNotFound() {
            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.empty());

            assertThrows(UserNotFoundException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));
        }

        @Test
        @DisplayName("Usuário banido lança UserBannedFromGameException sem escrita")
        void execute_WhenBanned_ShouldThrowForbidden() {
            User guest = guest();
            guest.ban(null, "abuse");

            when(googleTokenService.verify(token)).thenReturn(payload);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(guest));

            assertThrows(UserBannedFromGameException.class,
                    () -> useCase.execute(new LinkGoogleAccountInput(userId, token)));

            verify(userRepository, never()).linkGoogle(any(UUID.class), anyString(), anyString());
        }
    }
}
