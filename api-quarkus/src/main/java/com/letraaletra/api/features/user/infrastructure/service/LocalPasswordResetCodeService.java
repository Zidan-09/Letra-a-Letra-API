package com.letraaletra.api.features.user.infrastructure.service;

import com.letraaletra.api.features.user.application.port.ResetCodeService;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Port Quarkus do {@code LocalPasswordResetCodeService} Spring
 * ({@code @Profile("test")}): codigo fixo "123456" para os testes/E2E.
 * Ativo somente no build profile "test" (E2E depende disso).
 */
@IfBuildProfile("test")
@ApplicationScoped
public class LocalPasswordResetCodeService implements ResetCodeService {

    @Override
    public String generate() {
        return "123456";
    }
}
