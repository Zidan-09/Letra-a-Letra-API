package com.letraaletra.api.features.user.infrastructure.service;

import com.letraaletra.api.features.user.application.port.ResetCodeService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Seleciona o {@link ResetCodeService} pelo profile ativo, espelhando o
 * {@code @Profile} runtime do Spring: profile "test" usa o codigo fixo
 * local ("123456", dependencia do E2E); demais usam SecureRandom.
 * {@code @IfBuildProfile}/{@code @UnlessBuildProfile} sao build-time e
 * nao servem para o JAR empacotado com {@code QUARKUS_PROFILE=test}.
 * Os beans reais usam qualifiers proprios, deixando este como unico
 * {@code @Default} do tipo.
 */
@ApplicationScoped
public class ResetCodeServiceRouter implements ResetCodeService {

    @Inject
    @LocalResetCode
    ResetCodeService local;

    @Inject
    @SecureResetCode
    ResetCodeService secure;

    @ConfigProperty(name = "quarkus.profile", defaultValue = "prod")
    String profile;

    @Override
    public String generate() {
        ResetCodeService delegate = "test".equals(profile) ? local : secure;
        return delegate.generate();
    }
}
