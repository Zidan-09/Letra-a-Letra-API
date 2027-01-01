package com.letraaletra.api.features.admin.application.output;

import java.time.Instant;

public record GetApiInfoOutput(
        String name,
        String version,
        String environment,
        String frameworkName,
        String frameworkVersion,
        String javaVersion,
        String databaseEngine,
        String databaseVersion,
        Instant startedAt,
        long uptimeSeconds,
        String operatingSystem
) {
}
