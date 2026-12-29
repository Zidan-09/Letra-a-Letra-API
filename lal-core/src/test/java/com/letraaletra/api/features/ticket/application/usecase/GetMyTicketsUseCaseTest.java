package com.letraaletra.api.features.ticket.application.usecase;

import com.letraaletra.api.features.ticket.application.input.GetMyTicketsInput;
import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketStatus;
import com.letraaletra.api.features.ticket.domain.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetMyTicketsUseCaseTest {

    @Mock
    private TicketRepository ticketRepository;

    private GetMyTicketsUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetMyTicketsUseCase(ticketRepository);
    }

    private TicketDetails buildTicketDetails(UUID ticketId, UUID userId) {
        return new TicketDetails(
                ticketId,
                userId,
                "player",
                TicketCategory.OTHER,
                TicketStatus.PENDING,
                "General doubt",
                "How does the matchmaking rating work exactly?",
                null,
                null,
                null,
                null,
                LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("Should query tickets strictly by the user id resolved from the principal")
    void shouldQueryByPrincipalUserId() {
        UUID userId = UUID.randomUUID();
        when(ticketRepository.findUserTickets(eq(userId), any()))
                .thenReturn(PageResult.of(List.of(), 0, 0, 20));

        useCase.execute(new GetMyTicketsInput(userId, 0, 20, SortSpec.unsorted()));

        verify(ticketRepository).findUserTickets(eq(userId), any());
    }

    @Test
    @DisplayName("Should return the page produced by the repository")
    void shouldReturnRepositoryPage() {
        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        TicketDetails ticketDetails = buildTicketDetails(ticketId, userId);
        PageResult<TicketDetails> page = new PageResult<>(List.of(ticketDetails), 1, 0, 1, SortSpec.unsorted());
        when(ticketRepository.findUserTickets(eq(userId), any()))
                .thenReturn(page);

        var output = useCase.execute(new GetMyTicketsInput(userId, 0, 20, SortSpec.unsorted()));

        assertEquals(1, output.tickets().getContent().size());
        assertEquals(ticketId, output.tickets().getContent().getFirst().ticketId());
    }
}
