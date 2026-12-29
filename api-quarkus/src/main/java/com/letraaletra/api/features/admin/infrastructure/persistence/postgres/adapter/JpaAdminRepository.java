package com.letraaletra.api.features.admin.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.AdminsPage;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminJpaEntity;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminPermissionId;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.entity.AdminPermissionJpaEntity;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.mapper.AdminJpaMapper;
import com.letraaletra.api.features.admin.infrastructure.persistence.postgres.mapper.AdminProcedureMapper;
import com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaAdminRepository} (Spring).
 * Procedures {@code sp_admin_*} via JDBC Agroal com fallback EntityManager.
 */
@ApplicationScoped
public class JpaAdminRepository implements AdminRepository {

    private static final Set<String> ALLOWED_SORTS = Set.of("name", "email", "createdAt");

    private final EntityManager entityManager;
    private final DataSource dataSource;

    @Inject
    public JpaAdminRepository(EntityManager entityManager, DataSource dataSource) {
        this.entityManager = entityManager;
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Admin> find(UUID adminId) {
        try {
            List<Admin> rows = queryAdmins("SELECT * FROM sp_admin_find_by_id(?)", adminId);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFind(adminId);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public Optional<Admin> findByEmail(String email) {
        try {
            List<Admin> rows = queryAdmins("SELECT * FROM sp_admin_find_by_email(?)", email);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFindByEmail(email);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public PageResult<Admin> getAdmins(AdminsPage page) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sp_admin_find_page(?, ?)")) {
            ps.setInt(1, page.size());
            ps.setInt(2, page.page() * page.size());
            List<Admin> content = new ArrayList<>();
            long total = 0L;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    content.add(AdminProcedureMapper.toDomain(rs));
                    total = rs.getLong("total_count");
                }
            }
            if (content.isEmpty()) {
                return new PageResult<>(List.of(), 0, page.page(), page.size(), page.sort());
            }
            return new PageResult<>(content, total, page.page(), page.size(), page.sort());
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyGetAdmins(page);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public boolean existsByEmail(String email) {
        Long c = entityManager.createQuery(
                        "SELECT COUNT(a) FROM AdminJpaEntity a WHERE a.email = :email", Long.class)
                .setParameter("email", email)
                .getSingleResult();
        return c != null && c > 0;
    }

    @Override
    @Transactional
    public void save(Admin admin) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareCall(
                     "CALL sp_admin_save(?, ?, ?, ?, ?, ?, ?::jsonb)")) {
            ps.setObject(1, admin.getId());
            ps.setString(2, admin.getName());
            ps.setString(3, admin.getEmail());
            ps.setString(4, admin.getPasswordHash());
            ps.setObject(5, admin.getTokenVersion());
            ps.setBoolean(6, admin.isSuper());
            ps.setString(7, AdminProcedureMapper.permissionsToJson(admin));
            ps.execute();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                legacySave(admin);
                return;
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    @Override
    public long count() {
        Long c = entityManager.createQuery("SELECT COUNT(a) FROM AdminJpaEntity a", Long.class)
                .getSingleResult();
        return c == null ? 0L : c;
    }

    @Override
    @Transactional
    public void delete(Admin admin) {
        AdminJpaEntity entity = AdminJpaMapper.toEntity(admin);
        AdminJpaEntity managed = entityManager.find(AdminJpaEntity.class, entity.getId());
        if (managed != null) {
            entityManager.remove(managed);
        }
    }

    // ---------- legacy / fallback ----------

    private List<Admin> queryAdmins(String sql, Object param) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                List<Admin> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(AdminProcedureMapper.toDomain(rs));
                }
                return out;
            }
        }
    }

    private Optional<Admin> legacyFind(UUID adminId) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT a FROM AdminJpaEntity a WHERE a.id = :id", AdminJpaEntity.class)
                .setParameter("id", adminId)
                .getResultStream().findFirst()
                .map(entity -> AdminJpaMapper.toDomain(entity, loadPermissions(entity.getId())));
    }

    private Optional<Admin> legacyFindByEmail(String email) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT a FROM AdminJpaEntity a WHERE a.email = :email", AdminJpaEntity.class)
                .setParameter("email", email)
                .getResultStream().findFirst()
                .map(entity -> AdminJpaMapper.toDomain(entity, loadPermissions(entity.getId())));
    }

    private PageResult<Admin> legacyGetAdmins(AdminsPage page) {
        String base = "SELECT a FROM AdminJpaEntity a";
        var query = entityManager.createQuery(base + orderBy(page.sort()), AdminJpaEntity.class);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<AdminJpaEntity> entities = query.getResultList();
        Map<UUID, List<AdminPermissionJpaEntity>> byAdmin = loadPermissionsGrouped(
                entities.stream().map(AdminJpaEntity::getId).toList());
        List<Admin> content = entities.stream()
                .map(e -> AdminJpaMapper.toDomain(e, byAdmin.getOrDefault(e.getId(), List.of())))
                .toList();
        Long total = entityManager.createQuery("SELECT COUNT(a) FROM AdminJpaEntity a", Long.class)
                .getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total, page.page(), page.size(), page.sort());
    }

    private void legacySave(Admin admin) {
        AdminJpaEntity entity = AdminJpaMapper.toEntity(admin);
        AdminJpaEntity managed = entityManager.find(AdminJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
        entityManager.flush();
        entityManager.createQuery("DELETE FROM AdminPermissionJpaEntity p WHERE p.id.adminId = :adminId")
                .setParameter("adminId", admin.getId())
                .executeUpdate();
        entityManager.clear();
        for (AdminPermissionJpaEntity permission : AdminJpaMapper.toPermissionEntities(admin)) {
            entityManager.persist(permission);
        }
    }

    private List<AdminPermissionJpaEntity> loadPermissions(UUID adminId) {
        return entityManager.createQuery(
                        "SELECT p FROM AdminPermissionJpaEntity p WHERE p.id.adminId = :adminId",
                        AdminPermissionJpaEntity.class)
                .setParameter("adminId", adminId)
                .getResultList();
    }

    private Map<UUID, List<AdminPermissionJpaEntity>> loadPermissionsGrouped(List<UUID> adminIds) {
        if (adminIds.isEmpty()) {
            return Map.of();
        }
        return entityManager.createQuery(
                        "SELECT p FROM AdminPermissionJpaEntity p WHERE p.id.adminId IN :ids",
                        AdminPermissionJpaEntity.class)
                .setParameter("ids", adminIds)
                .getResultList()
                .stream()
                .collect(Collectors.groupingBy(p -> p.getId().getAdminId()));
    }

    private String orderBy(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (SortSpec.Order order : sort.getOrders()) {
            if (!ALLOWED_SORTS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
            }
            String jpqlField = order.getProperty().equals("createdAt") ? "a.createdAt" : "a." + order.getProperty();
            parts.add(jpqlField + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }

    private boolean isProcedureMissing(Throwable ex) {
        for (Throwable cur = ex; cur != null; cur = cur.getCause()) {
            if (cur instanceof SQLException sql) {
                String state = sql.getSQLState();
                if ("42883".equals(state) || "42P01".equals(state) || "42501".equals(state)) {
                    return true;
                }
            }
            // Erros de dominio (Pxxxx) e de constraint NAO sao "procedure ausente":
            // cair no fallback EM apos um erro da procedure dentro do @Transactional
            // envenenaria a tx ("current transaction is aborted").
            if (cur instanceof SQLException sql2) {
                String st = sql2.getSQLState();
                if (st != null && (st.startsWith("P0") || st.equals("23505") || st.equals("23514")
                        || st.equals("23503") || st.equals("22001"))) {
                    return false;
                }
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase();
                if (lower.contains("sp_") || lower.contains("h2") || lower.contains("syntax error")
                        || lower.contains("function") || lower.contains("procedure")
                        || lower.contains("does not exist")) {
                    return true;
                }
            }
            if (cur.getCause() == cur) {
                break;
            }
        }
        return false;
    }

    // Referencia mantida para o id composto (paridade estrutural com o Spring).
    @SuppressWarnings("unused")
    private static AdminPermissionId permissionId(UUID adminId) {
        AdminPermissionId id = new AdminPermissionId();
        id.setAdminId(adminId);
        return id;
    }
}
