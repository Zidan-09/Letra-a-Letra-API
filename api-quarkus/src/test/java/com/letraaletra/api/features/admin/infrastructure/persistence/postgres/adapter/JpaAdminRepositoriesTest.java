package com.letraaletra.api.features.admin.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.AdminPasswordResetToken;
import com.letraaletra.api.features.admin.domain.AdminPasswordSetupToken;
import com.letraaletra.api.features.admin.domain.AdminsPage;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest do admin: {@code sp_admin_*}
 * via JDBC + fallback EM, tokens com @Modifying (flush/clear).
 */
@QuarkusTest
@DisplayName("JpaAdminRepositories (Quarkus/Postgres)")
class JpaAdminRepositoriesTest {

    @Inject
    JpaAdminRepository adminRepository;

    @Inject
    JpaAdminPasswordResetTokenRepository resetTokenRepository;

    @Inject
    JpaAdminTokenRepository setupTokenRepository;

    @Test
    @DisplayName("save + find por id/email (sp_admin_save/sp_admin_find_*)")
    void saveAndFind_ShouldRoundTrip() {
        Admin admin = newAdmin();
        adminRepository.save(admin);

        Optional<Admin> byId = adminRepository.find(admin.getId());
        assertTrue(byId.isPresent());
        assertEquals(admin.getEmail(), byId.get().getEmail());

        assertTrue(adminRepository.findByEmail(admin.getEmail()).isPresent());
        assertTrue(adminRepository.existsByEmail(admin.getEmail()));
        assertFalse(adminRepository.existsByEmail("ghost-" + suffix() + "@t.local"));
        assertTrue(adminRepository.find(UUID.randomUUID()).isEmpty());
        assertTrue(adminRepository.count() >= 1);
    }

    @Test
    @DisplayName("get paginado retorna metadados consistentes")
    void get_ShouldPage() {
        Admin admin = newAdmin();
        adminRepository.save(admin);

        // sp_admin_find_page ignora o sort (order fixo da procedure) e o DB
        // compartilhado tem >50 admins: valida metadados, nao a posicao.
        PageResult<Admin> page = adminRepository.getAdmins(new AdminsPage(0, 50, SortSpec.unsorted()));
        assertTrue(page.getTotalElements() >= 1);
        assertEquals(50, page.size());
        assertEquals(0, page.page());
        assertEquals(page.getTotalElements(), adminRepository.count());
        assertTrue(page.content().stream()
                .allMatch(a -> a.getId() != null && a.getEmail() != null));
        PageResult<Admin> far = adminRepository.getAdmins(new AdminsPage(9999, 5, SortSpec.unsorted()));
        assertTrue(far.content().isEmpty());
    }

    @Test
    @DisplayName("reset token: save + find + invalidateAllByAdminId (flush/clear)")
    void resetToken_ShouldInvalidateAll() {
        Admin admin = newAdmin();
        adminRepository.save(admin);

        AdminPasswordResetToken token = AdminPasswordResetToken.create(
                admin.getId(), "hash-" + suffix() + "-" + UUID.randomUUID());
        resetTokenRepository.save(token);

        assertTrue(resetTokenRepository.findById(token.getId()).isPresent());
        assertTrue(resetTokenRepository.findActiveByAdminId(admin.getId()).isPresent());

        resetTokenRepository.invalidateAllByAdminId(admin.getId());
        assertTrue(resetTokenRepository.findActiveByAdminId(admin.getId()).isEmpty());
    }

    @Test
    @DisplayName("setup token: save + findByTokenHash")
    void setupToken_ShouldRoundTrip() {
        Admin admin = newAdmin();
        adminRepository.save(admin);

        String hash = "setup-" + suffix() + "-" + UUID.randomUUID();
        AdminPasswordSetupToken token = AdminPasswordSetupToken.create(
                hash, admin.getId(), LocalDateTime.now().plusHours(1));
        setupTokenRepository.save(token);

        Optional<AdminPasswordSetupToken> found = setupTokenRepository.findByTokenHash(hash);
        assertTrue(found.isPresent());
        assertEquals(admin.getId(), found.get().getAdminId());
    }

    private Admin newAdmin() {
        String s = suffix();
        Permissions permissions = new Permissions();
        permissions.set(new Permission(PermissionKey.ADMIN, Set.of(PermissionAction.VIEW)));
        return Admin.restore(UUID.randomUUID(), "Admin " + s,
                "adm-" + s + "@t.local", "hash", UUID.randomUUID(), false,
                permissions, LocalDateTime.now());
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
