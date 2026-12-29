package com.letraaletra.api.features.admin.application.output;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record GetAdminsOutput(
        PageResult<Admin> admins
) {
}
