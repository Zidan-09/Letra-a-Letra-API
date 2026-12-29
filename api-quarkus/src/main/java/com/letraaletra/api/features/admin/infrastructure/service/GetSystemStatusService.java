package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.output.CpuOutput;
import com.letraaletra.api.features.admin.application.output.GetSystemStatusOutput;
import com.letraaletra.api.features.admin.application.output.MemoryOutput;
import com.letraaletra.api.features.admin.application.output.StorageOutput;
import com.letraaletra.api.features.admin.application.port.HealthChecker;
import com.letraaletra.api.features.admin.application.port.MeterChecker;
import com.letraaletra.api.features.admin.application.port.SystemStatusService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Port Quarkus de {@code GetSystemStatusService} (Spring), corpo identico.
 */
@ApplicationScoped
public class GetSystemStatusService implements SystemStatusService {

    @Inject
    MeterChecker meterChecker;

    @Inject
    HealthChecker healthChecker;

    @Override
    public GetSystemStatusOutput handle() {
        String health = healthChecker.getStatus();

        double systemCpuUsage = metric("system.cpu.usage");
        double processCpuUsage = metric("process.cpu.usage");

        double memoryUsed = metric("jvm.memory.used");
        double memoryMax = metric("jvm.memory.max");

        double diskFree = metric("disk.free");
        double diskTotal = metric("disk.total");

        double uptime = metric("process.uptime");

        return buildOutput(
                uptime,
                systemCpuUsage,
                processCpuUsage,
                memoryUsed,
                memoryMax,
                diskFree,
                diskTotal,
                health
        );
    }

    private double metric(String name) {
        Double value = meterChecker.find(name);

        return value == null
                ? 0
                : value;
    }

    private double percentage(double used, double total) {
        if (Double.isNaN(total)
                || Double.isInfinite(total)
                || total <= 0) {
            return 0;
        }

        double percentage = (used / total) * 100;

        if (Double.isNaN(percentage) || Double.isInfinite(percentage)) {
            return 0;
        }

        return Math.clamp(percentage, 0, 100);
    }

    private GetSystemStatusOutput buildOutput(
            double uptime,
            double systemCpuUsage,
            double processCpuUsage,
            double memoryUsed,
            double memoryMax,
            double diskFree,
            double diskTotal,
            String health
    ) {
        long totalStorage = (long) diskTotal;
        long freeStorage = (long) diskFree;
        long usedStorage = Math.max(0, totalStorage - freeStorage);

        return new GetSystemStatusOutput(
                (long) uptime,
                new CpuOutput(
                        systemCpuUsage,
                        processCpuUsage
                ),
                new MemoryOutput(
                        (long) memoryUsed,
                        (long) memoryMax,
                        percentage(memoryUsed, memoryMax)
                ),
                new StorageOutput(
                        usedStorage,
                        freeStorage,
                        totalStorage,
                        percentage(usedStorage, diskTotal)
                ),
                health
        );
    }
}
