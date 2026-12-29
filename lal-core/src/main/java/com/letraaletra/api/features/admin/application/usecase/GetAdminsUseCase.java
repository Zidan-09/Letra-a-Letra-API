package com.letraaletra.api.features.admin.application.usecase;

import com.letraaletra.api.features.admin.application.input.GetAdminsInput;
import com.letraaletra.api.features.admin.application.output.GetAdminsOutput;
import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.AdminsPage;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public class GetAdminsUseCase implements UseCase<GetAdminsInput, GetAdminsOutput> {
    private final AdminRepository adminRepository;
    private final AdminChecker adminChecker;

    public GetAdminsUseCase(
            AdminRepository adminRepository,
            AdminChecker adminChecker
    ) {
        this.adminRepository = adminRepository;
        this.adminChecker = adminChecker;
    }

    @Override
    public GetAdminsOutput execute(GetAdminsInput input) {
        adminChecker.check(input.principal(), PermissionKey.ADMIN, PermissionAction.VIEW);

        PageResult<Admin> admins = adminRepository.getAdmins(new AdminsPage(
                input.page(),
                input.size(),
                input.sort()
        ));

        return new GetAdminsOutput(admins);
    }
}
