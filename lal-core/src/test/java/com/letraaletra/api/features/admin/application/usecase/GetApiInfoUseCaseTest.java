package com.letraaletra.api.features.admin.application.usecase;

import com.letraaletra.api.features.admin.application.input.GetApiInfoInput;
import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;
import com.letraaletra.api.features.admin.application.port.ApiInfoProvider;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.security.exceptions.UserIsNotAdminException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("GetApiInfoUseCase Unit Tests")
class GetApiInfoUseCaseTest {

    @Mock
    private ApiInfoProvider apiInfoProvider;

    @InjectMocks
    private GetApiInfoUseCase useCase;

    private static GetApiInfoOutput sampleOutput() {
        return new GetApiInfoOutput(
                "api", "2.3.0-SNAPSHOT", "prod",
                "Quarkus", "3.20.3",
                "21.0.2+13.1",
                "postgresql", "16.4",
                Instant.parse("2027-01-01T12:00:00Z"), 86400, "Linux");
    }

    @Nested
    @DisplayName("Success Scenarios")
    class SuccessScenarios {

        @Test
        @DisplayName("Should return api info when principal is admin")
        void execute_WhenPrincipalIsAdmin_ShouldReturnOutput() {
            AuthenticatedUser principal = new AuthenticatedUser(UUID.randomUUID(), "admin", true, false);
            GetApiInfoInput input = new GetApiInfoInput(principal);
            GetApiInfoOutput expected = sampleOutput();

            given(apiInfoProvider.handle()).willReturn(expected);

            GetApiInfoOutput output = useCase.execute(input);

            assertNotNull(output);
            assertEquals(expected, output);

            verify(apiInfoProvider).handle();
        }

        @Test
        @DisplayName("Should return api info when principal is admin without granular permissions")
        void execute_WhenPrincipalIsAdminWithoutPermissions_ShouldReturnOutput() {
            // nenhum AdminChecker envolvido: apenas o perfil de administrador conta
            AuthenticatedUser principal = new AuthenticatedUser(UUID.randomUUID(), "admin", true, false);
            GetApiInfoInput input = new GetApiInfoInput(principal);
            GetApiInfoOutput expected = sampleOutput();

            given(apiInfoProvider.handle()).willReturn(expected);

            GetApiInfoOutput output = useCase.execute(input);

            assertEquals(expected, output);

            verify(apiInfoProvider).handle();
        }
    }

    @Nested
    @DisplayName("Validation and Exception Scenarios")
    class ExceptionScenarios {

        @Test
        @DisplayName("Should throw UserIsNotAdminException when principal is not admin")
        void execute_WhenPrincipalIsNotAdmin_ShouldThrowUserIsNotAdminException() {
            AuthenticatedUser principal = new AuthenticatedUser(UUID.randomUUID(), "user", false, false);
            GetApiInfoInput input = new GetApiInfoInput(principal);

            assertThrows(UserIsNotAdminException.class, () -> useCase.execute(input));

            verifyNoInteractions(apiInfoProvider);
        }

        @Test
        @DisplayName("Should propagate exception when apiInfoProvider fails")
        void execute_WhenProviderFails_ShouldPropagateException() {
            AuthenticatedUser principal = new AuthenticatedUser(UUID.randomUUID(), "admin", true, false);
            GetApiInfoInput input = new GetApiInfoInput(principal);

            given(apiInfoProvider.handle()).willThrow(new RuntimeException("runtime error"));

            assertThrows(RuntimeException.class, () -> useCase.execute(input));

            verify(apiInfoProvider).handle();
        }

        @Test
        @DisplayName("Should throw NullPointerException when input is null")
        void execute_WhenInputIsNull_ShouldThrowNullPointerException() {
            assertThrows(NullPointerException.class, () -> useCase.execute(null));

            verifyNoInteractions(apiInfoProvider);
        }
    }
}
