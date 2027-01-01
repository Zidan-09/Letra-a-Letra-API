package com.letraaletra.api.features.admin.infrastructure.presentation.mapper;

import com.letraaletra.api.features.admin.application.input.GetApiInfoInput;
import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.GetApiInfoResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;

public class GetApiInfoMapper {

    public static GetApiInfoInput toInput(AuthenticatedUser principal) {
        return new GetApiInfoInput(principal);
    }

    public static GetApiInfoResponse toResponse(GetApiInfoOutput output) {
        return new GetApiInfoResponse(
                output.name(),
                output.version(),
                output.environment(),
                new GetApiInfoResponse.FrameworkResponse(
                        output.frameworkName(),
                        output.frameworkVersion()
                ),
                output.javaVersion(),
                new GetApiInfoResponse.DatabaseResponse(
                        output.databaseEngine(),
                        output.databaseVersion()
                ),
                output.startedAt(),
                output.uptimeSeconds(),
                output.operatingSystem()
        );
    }
}
