package com.letraaletra.api.features.admin.domain.repository;

import com.letraaletra.api.shared.domain.pagination.PageResult;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.AdminsPage;

public interface GetAdmins {
    PageResult<Admin> getAdmins(AdminsPage page);
}
