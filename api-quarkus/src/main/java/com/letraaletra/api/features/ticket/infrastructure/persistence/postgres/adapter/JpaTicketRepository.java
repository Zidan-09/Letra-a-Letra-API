package com.letraaletra.api.features.ticket.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.ticket.domain.Ticket;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketFilter;
import com.letraaletra.api.features.ticket.domain.TicketsPage;
import com.letraaletra.api.features.ticket.domain.repository.TicketRepository;
import com.letraaletra.api.features.ticket.infrastructure.persistence.postgres.entity.TicketJpaEntity;
import com.letraaletra.api.features.ticket.infrastructure.persistence.postgres.mapper.TicketMapper;
import com.letraaletra.api.features.ticket.infrastructure.persistence.postgres.projection.TicketProjection;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.Query;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code JpaTicketRepository} (Spring).
 * As 11 queries nativas viram SQL nativo no EntityManager com contagem separada;
 * projecao de interface vira record (mapper intacto).
 */
@ApplicationScoped
public class JpaTicketRepository implements TicketRepository {

    private static final String CREATED_AT_FIELD = "createdAt";
    private static final Set<String> ALLOWED_SORTS = Set.of("createdAt", "status", "category", "subject");

    private static final String FIND_DETAILS = """
        SELECT
            t.ticket_id AS ticketId,
            t.user_id AS userId,
            u.username AS username,

            t.category AS category,
            t.status AS status,

            t.subject AS subject,
            t.description AS description,
            t.resolution_note AS resolutionNote,

            t.resolved_by_admin_id AS resolvedByAdminId,
            a.name AS adminName,

            t.resolved_at AS resolvedAt,
            t.created_at AS createdAt

        FROM "ticket" t

        JOIN "user" u
            ON u.user_id = t.user_id

        LEFT JOIN "admin" a
            ON a.admin_id = t.resolved_by_admin_id
    """;

    private static final String COUNT_BASE = """
        SELECT COUNT(t.ticket_id)
        FROM "ticket" t
        JOIN "user" u
            ON u.user_id = t.user_id
        LEFT JOIN "admin" a
            ON a.admin_id = t.resolved_by_admin_id
    """;

    private final EntityManager entityManager;

    @Inject
    public JpaTicketRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void save(Ticket ticket) {
        TicketJpaEntity entity = TicketMapper.toEntity(ticket);
        TicketJpaEntity managed = entityManager.find(TicketJpaEntity.class, entity.getId());
        if (managed == null) {
            entityManager.persist(entity);
        } else {
            entityManager.merge(entity);
        }
    }

    @Override
    public Optional<TicketDetails> findDetailsById(UUID ticketId) {
        Query query = entityManager.createNativeQuery(FIND_DETAILS + " WHERE t.ticket_id = :ticketId");
        query.setParameter("ticketId", ticketId);
        try {
            Object[] row = (Object[]) query.getSingleResult();
            return Optional.of(TicketMapper.toDetails(toProjection(row)));
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Ticket> findById(UUID ticketId) {
        entityManager.clear();
        return entityManager.createQuery(
                        "SELECT t FROM TicketJpaEntity t WHERE t.id = :id", TicketJpaEntity.class)
                .setParameter("id", ticketId)
                .getResultStream().findFirst()
                .map(TicketMapper::toDomain);
    }

    @Override
    public PageResult<TicketDetails> findUserTickets(UUID userId, TicketsPage page) {
        return pageDetails(" WHERE t.user_id = :userId", p -> p.setParameter("userId", userId), page);
    }

    @Override
    public PageResult<TicketDetails> findTickets(TicketFilter filter, TicketsPage page) {
        List<String> conditions = new ArrayList<>();
        if (filter.category() != null) conditions.add("t.category = :category");
        if (filter.status() != null) conditions.add("t.status = :status");
        if (filter.userId() != null) conditions.add("t.user_id = :userId");
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        return pageDetails(where, q -> {
            if (filter.category() != null) q.setParameter("category", filter.category().name());
            if (filter.status() != null) q.setParameter("status", filter.status().name());
            if (filter.userId() != null) q.setParameter("userId", filter.userId());
        }, page);
    }

    @Override
    public PageResult<TicketDetails> findByUsername(String username, TicketsPage page) {
        return pageDetails(" WHERE u.username = :username",
                q -> q.setParameter("username", username), page);
    }

    private PageResult<TicketDetails> pageDetails(String where, java.util.function.Consumer<Query> binder,
                                                  TicketsPage page) {
        SortSpec sort = page.sort() != null && !page.sort().isUnsorted()
                ? page.sort() : SortSpec.by(CREATED_AT_FIELD);
        Query query = entityManager.createNativeQuery(
                FIND_DETAILS + where + orderBy(sort));
        binder.accept(query);
        query.setFirstResult(page.page() * page.size());
        query.setMaxResults(page.size());
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<TicketDetails> content = rows.stream()
                .map(this::toProjection)
                .map(TicketMapper::toDetails)
                .toList();

        Query countQuery = entityManager.createNativeQuery(COUNT_BASE + where);
        binder.accept(countQuery);
        Number total = (Number) countQuery.getSingleResult();
        long totalElements = total == null ? 0L : total.longValue();
        return new PageResult<>(content, totalElements, page.page(), page.size(), page.sort());
    }

    private TicketProjection toProjection(Object[] row) {
        return new TicketProjectionRecord(
                toUuid(row[0]),
                toUuid(row[1]),
                (String) row[2],
                enumValue(row[3], com.letraaletra.api.features.ticket.domain.TicketCategory.class),
                enumValue(row[4], com.letraaletra.api.features.ticket.domain.TicketStatus.class),
                (String) row[5],
                (String) row[6],
                (String) row[7],
                toUuid(row[8]),
                (String) row[9],
                toLocalDateTime(row[10]),
                toLocalDateTime(row[11]));
    }

    private String orderBy(SortSpec sort) {
        List<String> parts = new ArrayList<>();
        for (SortSpec.Order order : sort.getOrders()) {
            if (!ALLOWED_SORTS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
            }
            String column = switch (order.getProperty()) {
                case "createdAt" -> "t.created_at";
                case "status" -> "t.status";
                case "category" -> "t.category";
                case "subject" -> "t.subject";
                default -> "t.created_at";
            };
            parts.add(column + (order.isDescending() ? " DESC" : " ASC"));
        }
        return parts.isEmpty() ? "" : " ORDER BY " + String.join(", ", parts);
    }

    private static UUID toUuid(Object value) {
        if (value == null) return null;
        if (value instanceof UUID uuid) return uuid;
        return UUID.fromString(value.toString());
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        if (value == null) return null;
        if (value instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        if (value instanceof java.time.OffsetDateTime odt) return odt.toLocalDateTime();
        if (value instanceof LocalDateTime ldt) return ldt;
        String s = value.toString().replace(' ', 'T');
        if (s.endsWith("Z") || s.contains("+") || s.lastIndexOf('-') > 10) {
            return java.time.OffsetDateTime.parse(s).toLocalDateTime();
        }
        return LocalDateTime.parse(s);
    }

    private static <E extends Enum<E>> E enumValue(Object value, Class<E> type) {
        if (value == null) return null;
        if (type.isInstance(value)) return type.cast(value);
        return Enum.valueOf(type, value.toString());
    }

    private record TicketProjectionRecord(
            UUID ticketId,
            UUID userId,
            String username,
            com.letraaletra.api.features.ticket.domain.TicketCategory category,
            com.letraaletra.api.features.ticket.domain.TicketStatus status,
            String subject,
            String description,
            String resolutionNote,
            UUID resolvedByAdminId,
            String adminName,
            LocalDateTime resolvedAt,
            LocalDateTime createdAt
    ) implements TicketProjection {
        @Override public UUID getTicketId() { return ticketId; }
        @Override public UUID getUserId() { return userId; }
        @Override public String getUsername() { return username; }
        @Override public com.letraaletra.api.features.ticket.domain.TicketCategory getCategory() { return category; }
        @Override public com.letraaletra.api.features.ticket.domain.TicketStatus getStatus() { return status; }
        @Override public String getSubject() { return subject; }
        @Override public String getDescription() { return description; }
        @Override public String getResolutionNote() { return resolutionNote; }
        @Override public UUID getResolvedByAdminId() { return resolvedByAdminId; }
        @Override public String getAdminName() { return adminName; }
        @Override public LocalDateTime getResolvedAt() { return resolvedAt; }
        @Override public LocalDateTime getCreatedAt() { return createdAt; }
    }
}
