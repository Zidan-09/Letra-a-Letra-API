package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.port.HealthChecker;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Port Quarkus de {@code HealthCheckImp} (Spring): no Quarkus o endpoint
 * proprio ({@code HealthResource}) sempre responde UP quando o processo
 * esta de pe; o Spring consultava o Actuator. Sem
 * {@code quarkus-smallrye-health} na aplicacao (decisao Fase 3, corpo
 * byte-identico), o status do painel e "UP".
 */
@ApplicationScoped
public class HealthCheckImp implements HealthChecker {

    @Override
    public String getStatus() {
        return "UP";
    }
}
