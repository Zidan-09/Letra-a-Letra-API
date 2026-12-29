package com.letraaletra.api.features.user.infrastructure.service;

import com.letraaletra.api.features.user.application.port.ResetCodeService;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Port Quarkus do {@code LocalPasswordResetCodeService} Spring
 * ({@code @Profile("test")}): codigo fixo "123456" para os testes/E2E.
 * Selecionado em runtime pelo {@code ResetCodeServiceRouter} quando o
 * profile ativo e "test" (E2E depende disso, inclusive no JAR empacotado
 * com {@code QUARKUS_PROFILE=test}).
 */
@ApplicationScoped
@LocalResetCode
public class LocalPasswordResetCodeService implements ResetCodeService {

    @Override
    public String generate() {
        return "123456";
    }
}
