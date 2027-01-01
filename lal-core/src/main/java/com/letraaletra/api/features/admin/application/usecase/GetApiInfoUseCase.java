package com.letraaletra.api.features.admin.application.usecase;

import com.letraaletra.api.features.admin.application.input.GetApiInfoInput;
import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;
import com.letraaletra.api.features.admin.application.port.ApiInfoProvider;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.security.exceptions.UserIsNotAdminException;

public class GetApiInfoUseCase implements UseCase<GetApiInfoInput, GetApiInfoOutput> {
    private final ApiInfoProvider apiInfoProvider;

    public GetApiInfoUseCase(
            ApiInfoProvider apiInfoProvider
    ) {
        this.apiInfoProvider = apiInfoProvider;
    }

    @Override
    public GetApiInfoOutput execute(GetApiInfoInput input) {
        if (!input.principal().isAdmin()) throw new UserIsNotAdminException();

        return apiInfoProvider.handle();
    }
}
