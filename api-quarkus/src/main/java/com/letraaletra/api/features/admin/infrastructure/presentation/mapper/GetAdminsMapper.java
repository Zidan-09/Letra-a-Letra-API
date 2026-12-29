package com.letraaletra.api.features.admin.infrastructure.presentation.mapper;

import com.letraaletra.api.features.admin.application.input.GetAdminsInput;
import com.letraaletra.api.features.admin.application.output.GetAdminsOutput;
import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.admin.AdminResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.Set;

public class GetAdminsMapper {
    private static final Set<String> ALLOWED_SORTS = Set.of("name", "email", "createdAt");

    public static GetAdminsInput toInput(AuthenticatedUser principal, PageQuery.Sanitized pages) {
        return new GetAdminsInput(
                principal,
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<AdminResponse> toResponse(GetAdminsOutput output) {
        PageResult<Admin> page = output.admins();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(AdminResponseMapper::toResponse)
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
