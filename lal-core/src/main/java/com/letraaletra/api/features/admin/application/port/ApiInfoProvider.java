package com.letraaletra.api.features.admin.application.port;

import com.letraaletra.api.features.admin.application.output.GetApiInfoOutput;

public interface ApiInfoProvider {
    GetApiInfoOutput handle();
}
