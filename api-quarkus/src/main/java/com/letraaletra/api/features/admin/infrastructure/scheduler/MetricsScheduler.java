package com.letraaletra.api.features.admin.infrastructure.scheduler;

import com.letraaletra.api.features.admin.application.output.GetApplicationStatusOutput;
import com.letraaletra.api.features.admin.application.output.GetSystemStatusOutput;
import com.letraaletra.api.features.admin.application.port.AdminNotifier;
import com.letraaletra.api.features.admin.application.port.ApplicationStatusService;
import com.letraaletra.api.features.admin.application.port.SystemStatusService;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.MetricsWsResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.MetricsMapper;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Port Quarkus (Fase 8) do {@code MetricsScheduler} Spring:
 * {@code @Scheduled(fixedRate=1000)} empurra frame METRICS ao painel
 * a cada segundo.
 */
@ApplicationScoped
public class MetricsScheduler {

    @Inject
    SystemStatusService systemStatusService;

    @Inject
    ApplicationStatusService applicationStatusService;

    @Inject
    AdminNotifier notifier;

    @Scheduled(every = "1s")
    public void processMetrics() {
        GetSystemStatusOutput systemStatusOutput = systemStatusService.handle();
        GetApplicationStatusOutput applicationStatusOutput = applicationStatusService.handle();

        MetricsWsResponse dto = MetricsMapper.toResponse(systemStatusOutput, applicationStatusOutput);

        notifier.updateMetrics(dto);
    }
}
