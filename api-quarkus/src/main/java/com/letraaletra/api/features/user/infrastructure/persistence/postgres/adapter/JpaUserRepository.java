package com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.user.domain.UsersPage;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.effect.UserEffect;
import com.letraaletra.api.features.user.domain.exception.EmailAlreadyInUseException;
import com.letraaletra.api.features.user.domain.exception.GoogleAlreadyInUseException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserActiveEffectJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserStatsJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserWalletJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserActiveEffectJpaMapper;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserJpaMapper;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserProcedureMapper;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserStatsJpaMapper;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserTupleMapper;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper.UserWalletJpaMapper;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.projection.UserProjection;
import com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaUserRepository} (Spring).
 *
 * <p>Mesma semantica: tenta os stored procedures {@code sp_user_*} via JDBC
 * Agroal e cai para o caminho EntityManager (legacy) quando a procedure
 * nao existe (42501/42883 ou mensagem), traduzindo os demais erros por
 * {@link ProcedureExceptionTranslator}. Sem Spring Data, sem JdbcTemplate:
 * {@code EntityManager} + {@code DataSource}.</p>
 */
@ApplicationScoped
public class JpaUserRepository implements UserRepository {

    private static final String FIND_DETAILS = """
    SELECT
        u.id AS userId,
        u.username AS username,
        u.email AS email,
        u.passwordHash AS passwordHash,
        u.googleId AS googleId,
        u.tokenVersion as tokenVersion,

        u.currentGameId AS currentGameId,

        b.type AS banType,
        b.reason AS banReason,
        b.expiresAt AS banExpiresAt,

        s.totalMatches AS totalMatches,
        s.totalWins AS totalWins,
        s.winStreak AS winStreak,
        s.level AS level,
        s.experience AS experience,
        s.rankingPoints AS rankingPoints,

        w.softCoins AS softCoins,
        w.hardGems AS hardGems,

        u.createdAt AS createdAt

    FROM UserJpaEntity u

    JOIN UserStatsJpaEntity s
        ON s.userId = u.id

    JOIN UserWalletJpaEntity w
        ON w.userId = u.id

    LEFT JOIN BanHistoryJpaEntity b
        ON b.userId = u.id
       AND b.removedAt IS NULL
       AND (b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)
    """;

    private static final Set<String> ALLOWED_SORTS = Set.of(
            "username", "email", "createdAt", "totalMatches", "rankingPoints", "level");

    private final EntityManager entityManager;
    private final DataSource dataSource;

    @Inject
    public JpaUserRepository(EntityManager entityManager, DataSource dataSource) {
        this.entityManager = entityManager;
        this.dataSource = dataSource;
    }

    // ---------- save ----------

    @Override
    @Transactional
    public void save(User user) {
        saveUser(user);
        replaceEffects(user);
    }

    @Override
    @Transactional
    public void saveAll(List<User> users) {
        users.forEach(this::save);
    }

    private void replaceEffects(User user) {
        entityManager.createQuery(
                        "DELETE FROM UserActiveEffectJpaEntity e WHERE e.userId = :userId")
                .setParameter("userId", user.getUserId())
                .executeUpdate();
        for (UserEffect effect : user.getActiveEffects().getEffects()) {
            entityManager.persist(UserActiveEffectJpaMapper.toEntity(user.getUserId(), effect));
        }
    }

    private void saveUser(User user) {
        if (dataSource == null) {
            legacySave(user);
            return;
        }
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareCall(
                     "CALL sp_user_save(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, user.getUserId());
            ps.setString(2, user.getUsername());
            ps.setString(3, user.getEmail());
            ps.setString(4, user.getPasswordHash());
            ps.setObject(5, user.getTokenVersion());
            ps.setString(6, user.getGoogleId());
            ps.setObject(7, user.getCurrentGameId());
            ps.setTimestamp(8, user.getCreatedAt() != null ? Timestamp.valueOf(user.getCreatedAt()) : null);
            ps.setInt(9, user.getStats().getTotalMatches());
            ps.setInt(10, user.getStats().getTotalWins());
            ps.setInt(11, user.getStats().getWinStreak());
            ps.setInt(12, user.getStats().getLevel());
            ps.setInt(13, user.getStats().getExperience());
            ps.setInt(14, user.getStats().getRankingPoints());
            ps.setLong(15, user.getWallet().getBalance().coins());
            ps.setLong(16, user.getWallet().getBalance().gems());
            ps.execute();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) {
                legacySave(user);
                return;
            }
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private void legacySave(User user) {
        persistOrMerge(UserJpaMapper.toEntity(user));
        persistOrMerge(UserStatsJpaMapper.toEntity(user));
        persistOrMerge(UserWalletJpaMapper.toEntity(user));
    }

    private void persistOrMerge(UserJpaEntity entity) {
        UserJpaEntity managed = entityManager.find(UserJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    private void persistOrMerge(UserStatsJpaEntity entity) {
        UserStatsJpaEntity managed = entityManager.find(UserStatsJpaEntity.class, entity.getUserId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    private void persistOrMerge(UserWalletJpaEntity entity) {
        UserWalletJpaEntity managed = entityManager.find(UserWalletJpaEntity.class, entity.getUserId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    // ---------- exists / count ----------

    @Override
    public boolean exists(UUID id) {
        return entityManager.find(UserJpaEntity.class, id) != null;
    }

    @Override
    public boolean existsByEmail(String email) {
        return countWhere("u.email = :v", email) > 0;
    }

    @Override
    public boolean existsByNickname(String nickname) {
        return countWhere("u.username = :v", nickname) > 0;
    }

    @Override
    public long countUsers() {
        Long c = entityManager.createQuery("SELECT COUNT(u) FROM UserJpaEntity u", Long.class)
                .getSingleResult();
        return c == null ? 0L : c;
    }

    private long countWhere(String where, Object value) {
        Long c = entityManager.createQuery("SELECT COUNT(u) FROM UserJpaEntity u WHERE " + where, Long.class)
                .setParameter("v", value)
                .getSingleResult();
        return c == null ? 0L : c;
    }

    // ---------- finds (procedure -> fallback) ----------

    @Override
    public Optional<User> find(UUID id) {
        Optional<User> result = findInternal(id);
        result.ifPresent(this::attachEffects);
        return result;
    }

    @Override
    @Transactional
    public Optional<User> findByIdForUpdate(UUID id) {
        try {
            UserJpaEntity entity = entityManager.createQuery(
                            "SELECT u FROM UserJpaEntity u WHERE u.id = :id",
                            UserJpaEntity.class)
                    .setParameter("id", id)
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                    .getSingleResult();
            return legacyFind(id);
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    @Transactional
    public boolean linkEmailPassword(UUID userId, String email, String passwordHash) {
        try {
            int updated = entityManager.createQuery(
                            "UPDATE UserJpaEntity u SET u.email = :email, u.passwordHash = :passwordHash "
                                    + "WHERE u.id = :userId AND u.email IS NULL "
                                    + "AND u.passwordHash IS NULL AND u.googleId IS NULL")
                    .setParameter("email", email)
                    .setParameter("passwordHash", passwordHash)
                    .setParameter("userId", userId)
                    .executeUpdate();
            return updated == 1;
        } catch (PersistenceException e) {
            throw translateLinkConflict(e, "email");
        }
    }

    @Override
    @Transactional
    public boolean linkGoogle(UUID userId, String email, String googleId) {
        try {
            int updated = entityManager.createQuery(
                            "UPDATE UserJpaEntity u SET u.email = :email, u.googleId = :googleId "
                                    + "WHERE u.id = :userId AND u.email IS NULL "
                                    + "AND u.passwordHash IS NULL AND u.googleId IS NULL")
                    .setParameter("email", email)
                    .setParameter("googleId", googleId)
                    .setParameter("userId", userId)
                    .executeUpdate();
            return updated == 1;
        } catch (PersistenceException e) {
            throw translateLinkConflict(e, "google");
        }
    }

    private RuntimeException translateLinkConflict(PersistenceException e, String field) {
        for (Throwable cur = e; cur != null; cur = cur.getCause()) {
            if (cur instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                String msg = sql.getMessage() != null ? sql.getMessage().toLowerCase() : "";
                if (msg.contains("google")) {
                    return new GoogleAlreadyInUseException();
                }
                if (msg.contains("email")) {
                    return new EmailAlreadyInUseException();
                }
            }
            if (cur.getCause() == cur) {
                break;
            }
        }
        if ("google".equals(field)) {
            String msg = String.valueOf(e.getMessage()).toLowerCase();
            if (msg.contains("google")) {
                return new GoogleAlreadyInUseException();
            }
            if (msg.contains("email")) {
                return new EmailAlreadyInUseException();
            }
        } else {
            String msg = String.valueOf(e.getMessage()).toLowerCase();
            if (msg.contains("email")) {
                return new EmailAlreadyInUseException();
            }
            if (msg.contains("google")) {
                return new GoogleAlreadyInUseException();
            }
        }
        return ProcedureExceptionTranslator.translate(e);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        Optional<User> result = findByUsernameInternal(username);
        result.ifPresent(this::attachEffects);
        return result;
    }

    @Override
    public Optional<User> findByEmail(String email) {
        Optional<User> result = findByEmailInternal(email);
        result.ifPresent(this::attachEffects);
        return result;
    }

    @Override
    public Optional<User> findByGoogleId(String googleId) {
        Optional<User> result = findByGoogleIdInternal(googleId);
        result.ifPresent(this::attachEffects);
        return result;
    }

    @Override
    public List<User> findUsersById(List<UUID> ids) {
        return attachEffects(findUsersByIdInternal(ids));
    }

    private Optional<User> findInternal(UUID id) {
        if (dataSource == null) {
            return legacyFind(id);
        }
        try {
            List<User> rows = queryUsers("SELECT * FROM sp_user_find_by_id(?)", id);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFind(id);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private Optional<User> findByUsernameInternal(String username) {
        if (dataSource == null) {
            return legacyFindByUsername(username);
        }
        try {
            List<User> rows = queryUsers("SELECT * FROM sp_user_find_by_username(?)", username);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFindByUsername(username);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private Optional<User> findByEmailInternal(String email) {
        if (dataSource == null) {
            return legacyFindByEmail(email);
        }
        try {
            List<User> rows = queryUsers("SELECT * FROM sp_user_find_by_email(?)", email);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFindByEmail(email);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private Optional<User> findByGoogleIdInternal(String googleId) {
        if (dataSource == null) {
            return legacyFindByGoogleId(googleId);
        }
        try {
            List<User> rows = queryUsers("SELECT * FROM sp_user_find_by_google_id(?)", googleId);
            return rows.stream().findFirst();
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFindByGoogleId(googleId);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private List<User> findUsersByIdInternal(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        if (dataSource == null) {
            return legacyFindUsersById(ids);
        }
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sp_user_find_by_ids(?::uuid[])")) {
            ps.setArray(1, conn.createArrayOf("uuid", ids.toArray()));
            try (ResultSet rs = ps.executeQuery()) {
                List<User> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(UserProcedureMapper.toDomain(rs));
                }
                return out;
            }
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyFindUsersById(ids);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private List<User> queryUsers(String sql, Object param) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                List<User> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(UserProcedureMapper.toDomain(rs));
                }
                return out;
            }
        }
    }

    private Optional<User> legacyFind(UUID id) {
        return singleTuple(FIND_DETAILS + " WHERE u.id = :id", Map.of("id", id))
                .map(UserJpaMapper::toDomain);
    }

    private Optional<User> legacyFindByUsername(String username) {
        return singleTuple(FIND_DETAILS + " WHERE u.username = :username", Map.of("username", username))
                .map(UserJpaMapper::toDomain);
    }

    private Optional<User> legacyFindByEmail(String email) {
        return singleTuple(FIND_DETAILS + " WHERE u.email = :email", Map.of("email", email))
                .map(UserJpaMapper::toDomain);
    }

    private Optional<User> legacyFindByGoogleId(String googleId) {
        return singleTuple(FIND_DETAILS + " WHERE u.googleId = :googleId", Map.of("googleId", googleId))
                .map(UserJpaMapper::toDomain);
    }

    private List<User> legacyFindUsersById(List<UUID> ids) {
        TypedQuery<Tuple> q = entityManager.createQuery(FIND_DETAILS + " WHERE u.id IN :ids", Tuple.class);
        q.setParameter("ids", ids);
        return q.getResultList().stream()
                .map(UserTupleMapper::toProjection)
                .map(UserJpaMapper::toDomain)
                .toList();
    }

    // ---------- pageable (EntityManager) ----------

    @Override
    public PageResult<User> get(UsersPage page) {
        PageResult<User> result = getInternal(page);
        attachEffects(result.getContent());
        return result;
    }

    private PageResult<User> getInternal(UsersPage page) {
        if (dataSource == null) {
            return legacyGet(page);
        }
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sp_user_find_page(?, ?)")) {
            ps.setInt(1, page.size());
            ps.setInt(2, page.page() * page.size());
            List<User> content = new ArrayList<>();
            long total = 0L;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    content.add(UserProcedureMapper.toDomain(rs));
                    total = rs.getLong("total_count");
                }
            }
            if (content.isEmpty()) {
                return new PageResult<>(List.of(), 0, page.page(), page.size(), page.sort());
            }
            return new PageResult<>(content, total, page.page(), page.size(), page.sort());
        } catch (SQLException ex) {
            if (isProcedureMissing(ex)) return legacyGet(page);
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private PageResult<User> legacyGet(UsersPage page) {
        String dataJpql = FIND_DETAILS + orderBy(page.sort());
        String countJpql = countJpql(FIND_DETAILS);
        return paged(dataJpql, countJpql, page);
    }

    @Override
    public PageResult<User> search(String search, UsersPage page) {
        String base = FIND_DETAILS + " WHERE LOWER(u.username) LIKE LOWER(CONCAT('%', :search, '%'))";
        String ordered = base + """
             ORDER BY
             CASE
                 WHEN LOWER(u.username) LIKE LOWER(CONCAT(:search, '%')) THEN 0
                 ELSE 1
             END,
             u.username
            """;
        PageResult<User> result = paged(ordered, countJpql(base), page, Map.of("search", search));
        attachEffects(result.getContent());
        return result;
    }

    private PageResult<User> paged(String dataJpql, String countJpql, UsersPage page) {
        return paged(dataJpql, countJpql, page, Map.of());
    }

    private PageResult<User> paged(String dataJpql, String countJpql, UsersPage page, Map<String, ?> params) {
        TypedQuery<Tuple> query = entityManager.createQuery(dataJpql, Tuple.class);
        params.forEach(query::setParameter);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        List<User> content = query.getResultList().stream()
                .map(UserTupleMapper::toProjection)
                .map(UserJpaMapper::toDomain)
                .toList();
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        params.forEach(countQuery::setParameter);
        Long total = countQuery.getSingleResult();
        return new PageResult<>(content, total == null ? 0L : total, page.page(), page.size(), page.sort());
    }

    private static String countJpql(String base) {
        int from = base.indexOf("FROM");
        return "SELECT COUNT(u) " + base.substring(from);
    }

    private String orderBy(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (SortSpec.Order order : sort.getOrders()) {
            String property = order.getProperty();
            if (!ALLOWED_SORTS.contains(property)) {
                throw new IllegalArgumentException("Unsupported sort property: " + property);
            }
            String jpqlField = switch (property) {
                case "username", "email", "createdAt" -> "u." + property;
                case "totalMatches", "rankingPoints", "level" -> "s." + property;
                default -> "u." + property;
            };
            parts.add(jpqlField + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }

    // ---------- effects ----------

    private void attachEffects(User user) {
        findEffects(List.of(user.getUserId())).stream()
                .map(UserActiveEffectJpaMapper::toDomain)
                .forEach(user.getActiveEffects()::add);
    }

    private List<User> attachEffects(List<User> users) {
        if (users.isEmpty()) {
            return users;
        }
        Map<UUID, User> byId = new HashMap<>();
        for (User user : users) {
            byId.putIfAbsent(user.getUserId(), user);
        }
        for (UserActiveEffectJpaEntity entity : findEffects(byId.keySet())) {
            UserEffect effect = UserActiveEffectJpaMapper.toDomain(entity);
            byId.get(entity.getUserId()).getActiveEffects().add(effect);
        }
        return users;
    }

    private List<UserActiveEffectJpaEntity> findEffects(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery(
                        "SELECT e FROM UserActiveEffectJpaEntity e WHERE e.userId IN :ids",
                        UserActiveEffectJpaEntity.class)
                .setParameter("ids", new ArrayList<>(userIds))
                .getResultList();
    }

    // ---------- helpers ----------

    private Optional<UserProjection> singleTuple(String jpql, Map<String, ?> params) {
        TypedQuery<Tuple> query = entityManager.createQuery(jpql, Tuple.class);
        params.forEach(query::setParameter);
        try {
            return Optional.ofNullable(UserTupleMapper.toProjection(query.getSingleResult()));
        } catch (NoResultException e) {
            return Optional.empty();
        } catch (PersistenceException e) {
            throw ProcedureExceptionTranslator.translate(e);
        }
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
}
