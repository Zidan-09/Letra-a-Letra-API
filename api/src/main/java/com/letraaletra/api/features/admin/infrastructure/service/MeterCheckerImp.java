package com.letraaletra.api.features.admin.infrastructure.service;

import com.letraaletra.api.features.admin.application.port.MeterChecker;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MeterCheckerImp implements MeterChecker {
    private final MeterRegistry meterRegistry;

    @Override
    public Double find(String name) {
        Gauge gauge = meterRegistry.find(name)
                .gauge();
        return gauge == null ? null : gauge.value();
    }
}
