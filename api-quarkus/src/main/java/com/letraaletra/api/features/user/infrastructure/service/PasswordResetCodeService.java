package com.letraaletra.api.features.user.infrastructure.service;

import com.letraaletra.api.features.user.application.port.ResetCodeService;
import jakarta.enterprise.context.ApplicationScoped;
import java.security.SecureRandom;

/**
 * Port Quarkus do {@code PasswordResetCodeService} Spring
 * ({@code @Profile("!test")}): codigo numerico de 6 digitos via
 * {@link SecureRandom}. Selecionado em runtime pelo
 * {@code ResetCodeServiceRouter} (profile "test" usa o local; os demais,
 * este) — espelha o {@code @Profile} runtime do Spring.
 */
@ApplicationScoped
@SecureResetCode
public class PasswordResetCodeService implements ResetCodeService {
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String generate() {
        int code = secureRandom.nextInt(1_000_000);
        return String.format("%06d", code);
    }
}
