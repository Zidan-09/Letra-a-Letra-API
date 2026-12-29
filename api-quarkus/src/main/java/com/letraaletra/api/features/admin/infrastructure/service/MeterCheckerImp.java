package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.port.MeterChecker;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.BufferPoolMXBean;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Port Quarkus de {@code MeterCheckerImp} (Spring/Micrometer).
 * Sem {@code quarkus-micrometer} propriamente configurado os gauges
 * Micrometer do Spring nao existiriam (zeros permanentes); os mesmos
 * nomes sao resolvidos via MXBeans da JVM + disco local:
 * <ul>
 *   <li>{@code system.cpu.usage}/{@code process.cpu.usage} (0..1) — OperatingSystemMXBean;</li>
 *   <li>{@code jvm.memory.used}/{@code jvm.memory.max} (bytes heap) — MemoryMXBean;</li>
 *   <li>{@code disk.total}/{@code disk.free} (bytes) — raiz {@code logs/admin};</li>
 *   <li>{@code process.uptime} (segundos) — RuntimeMXBean.</li>
 * </ul>
 * Nomes desconhecidos retornam {@code null} (o servico de status trata
 * como 0, igual ao Spring quando o gauge inexiste).
 */
@ApplicationScoped
public class MeterCheckerImp implements MeterChecker {

    private final RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
    private final MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
    private final OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();

    @Override
    public Double find(String name) {
        try {
            switch (name) {
                case "system.cpu.usage":
                    return cpuUsage(os, true);
                case "process.cpu.usage":
                    return cpuUsage(os, false);
                case "jvm.memory.used":
                    return (double) heapUsed();
                case "jvm.memory.max":
                    return (double) heapMax();
                case "disk.total":
                    return (double) usableSpace(false);
                case "disk.free":
                    return (double) usableSpace(true);
                case "process.uptime":
                    return runtime.getUptime() / 1000.0d;
                default:
                    return null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private Double cpuUsage(OperatingSystemMXBean mx, boolean system) {
        if (mx instanceof com.sun.management.OperatingSystemMXBean sun) {
            double value = system ? sun.getSystemCpuLoad() : sun.getProcessCpuLoad();
            return value < 0 ? 0.0d : value;
        }
        return 0.0d;
    }

    private long heapUsed() {
        long used = 0;
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            used += Math.max(0, pool.getMemoryUsed());
        }
        used += memory.getHeapMemoryUsage().getUsed();
        return used;
    }

    private long heapMax() {
        long max = memory.getHeapMemoryUsage().getMax();
        return max < 0 ? 0 : max;
    }

    private long usableSpace(boolean free) {
        try {
            java.nio.file.Path root = Paths.get("logs", "admin");
            if (!Files.exists(root)) {
                root = Paths.get(".");
            }
            File file = root.toFile();
            return free ? file.getUsableSpace() : file.getTotalSpace();
        } catch (Exception e) {
            return 0L;
        }
    }
}
