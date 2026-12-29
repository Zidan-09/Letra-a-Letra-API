package com.letraaletra.api.features.admin.infrastructure.bootstrap;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Set;

@ApplicationScoped
public class AdminBootstrap {

    @ConfigProperty(name = "app.admin.bootstrap.password", defaultValue = "lalAdmin2026")
    String bootstrapPassword;

    @Inject
    AdminRepository repository;

    @Inject
    PasswordService passwordService;

    @Transactional
    void onStart(@Observes StartupEvent event) {
        if (repository.count() == 0) {
            Admin admin = Admin.create(
                    "admin",
                    "admin@localhost.com"
            );

            admin.activateAccount(
                    passwordService.hash(bootstrapPassword)
            );

            admin.getPermissions().set(new Permission(
                    PermissionKey.ADMIN,
                    Set.of(PermissionAction.CREATE, PermissionAction.EDIT, PermissionAction.VIEW)
            ));

            admin.promoteSuperAdmin();

            repository.save(admin);
        }
    }
}
