package com.letraaletra.api.features.user;

import com.letraaletra.api.features.user.infrastructure.presentation.mapper.AuthUserMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.CreateUserMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.EmailNormalizer;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.ForgotPasswordMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.LinkAccountMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.ResetPasswordMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.mapper.VerifyResetCodeMapper;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.AuthUserRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.CreateUserRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.ForgotPasswordRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.LinkEmailAccountRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.ResetPasswordRequest;
import com.letraaletra.api.features.user.infrastructure.presentation.dto.request.VerifyResetCodeRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EmailNormalizerTest {

    @Test
    @DisplayName("normalize aplica trim + lowercase e preserva null")
    void normalizeTrimsLowercasesAndPreservesNull() {
        assertEquals("user@t.local", EmailNormalizer.normalize("  User@T.Local  "));
        assertEquals("user@t.local", EmailNormalizer.normalize("user@t.local"));
        assertNull(EmailNormalizer.normalize(null));
    }

    @Test
    @DisplayName("mappers de create/auth/link/reset normalizam o email")
    void mappersNormalizeEmail() {
        String messy = "  MixedCase@T.Local ";
        String expected = "mixedcase@t.local";
        String password = "pw12345678";

        assertEquals(expected, CreateUserMapper.toInput(new CreateUserRequest(messy, password)).email());
        assertEquals(expected, AuthUserMapper.toInput(new AuthUserRequest(messy, password)).email());
        assertEquals(expected,
                LinkAccountMapper.toLinkEmailInput(UUID.randomUUID(), new LinkEmailAccountRequest(messy, password)).email());
        assertEquals(expected, ForgotPasswordMapper.toInput(new ForgotPasswordRequest(messy)).email());
        assertEquals(expected, ResetPasswordMapper.toInput(new ResetPasswordRequest(messy, "newpass123", "123456")).email());
        assertEquals(expected, VerifyResetCodeMapper.toInput(new VerifyResetCodeRequest(messy, "123456")).email());
    }
}
