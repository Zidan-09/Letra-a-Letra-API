package com.letraaletra.api.features.ticket.infrastructure.persistence.postgres.adapter;

import com.letraaletra.api.features.ticket.domain.Ticket;
import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketFilter;
import com.letraaletra.api.features.ticket.domain.TicketStatus;
import com.letraaletra.api.features.ticket.domain.TicketsPage;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.adapter.JpaUserRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port Quarkus (Fase 4) dos testes @DataJpaTest de ticket: 11 queries nativas
 * viram SQL nativo no EntityManager com contagem separada.
 */
@QuarkusTest
@DisplayName("JpaTicketRepository (Quarkus/Postgres)")
class JpaTicketRepositoryTest {

    @Inject
    JpaTicketRepository repository;

    @Inject
    JpaUserRepository userRepository;

    @Test
    @DisplayName("save + findById + findDetailsById (JOIN user)")
    void saveAndFind_ShouldRoundTrip() {
        User user = persistUser("tk");
        Ticket ticket = Ticket.create(user.getUserId(), TicketCategory.BUG,
                "Subject " + suffix(), "Description detalhada do problema.");
        repository.save(ticket);

        assertTrue(repository.findById(ticket.getTicketId()).isPresent());
        var details = repository.findDetailsById(ticket.getTicketId());
        assertTrue(details.isPresent());
        assertEquals(user.getUsername(), details.get().username());
        assertEquals(TicketCategory.BUG, details.get().category());
    }

    @Test
    @DisplayName("findUserTickets/findTickets/findByUsername paginados")
    void searches_ShouldPage() {
        User user = persistUser("tu");
        Ticket ticket = Ticket.create(user.getUserId(), TicketCategory.BUG,
                "Search Subject " + suffix(), "Description detalhada para busca.");
        repository.save(ticket);

        PageResult<com.letraaletra.api.features.ticket.domain.TicketDetails> byUser = repository.findUserTickets(user.getUserId(),
                new TicketsPage(0, 10, SortSpec.unsorted()));
        assertTrue(byUser.content().stream()
                .anyMatch(d -> d instanceof com.letraaletra.api.features.ticket.domain.TicketDetails td
                        && td.ticketId().equals(ticket.getTicketId())));

        PageResult<com.letraaletra.api.features.ticket.domain.TicketDetails> byFilter = repository.findTickets(
                new TicketFilter(TicketStatus.PENDING, TicketCategory.BUG, user.getUserId()),
                new TicketsPage(0, 10, SortSpec.by("createdAt")));
        assertEquals(1, byFilter.getTotalElements());

        PageResult<com.letraaletra.api.features.ticket.domain.TicketDetails> byUsername = repository.findByUsername(user.getUsername(),
                new TicketsPage(0, 10, SortSpec.unsorted()));
        assertEquals(1, byUsername.getTotalElements());

        PageResult<com.letraaletra.api.features.ticket.domain.TicketDetails> far = repository.findUserTickets(user.getUserId(),
                new TicketsPage(99999, 10, SortSpec.unsorted()));
        assertTrue(far.content().isEmpty());
        assertEquals(1, far.getTotalElements());
    }

    private User persistUser(String prefix) {
        String s = suffix();
        User user = User.create(prefix + s.substring(0, 6), prefix + s + "@t.local", "hash-" + s, null);
        userRepository.save(user);
        return user;
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
