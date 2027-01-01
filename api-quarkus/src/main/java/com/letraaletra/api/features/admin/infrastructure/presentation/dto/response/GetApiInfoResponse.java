package com.letraaletra.api.features.admin.infrastructure.presentation.dto.response;

import java.time.Instant;

public record GetApiInfoResponse(
        String name,
        String version,
        String environment,
        FrameworkResponse framework,
        String javaVersion,
        DatabaseResponse database,
        Instant startedAt,
        long uptimeSeconds,
        String operatingSystem
) {
    public record FrameworkResponse(
            String name,
            String version
    ) {
    }

    public record DatabaseResponse(
            String engine,
            String version
    ) {
    }
}
