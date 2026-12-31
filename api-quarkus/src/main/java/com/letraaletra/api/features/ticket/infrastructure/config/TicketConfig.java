package com.letraaletra.api.features.ticket.infrastructure.config;

import com.letraaletra.api.features.audit.application.port.BusinessAuditRecorder;
import com.letraaletra.api.features.ticket.application.input.CreateTicketInput;
import com.letraaletra.api.features.ticket.application.input.FindTicketsByUserUsernameInput;
import com.letraaletra.api.features.ticket.application.input.GetMyTicketsInput;
import com.letraaletra.api.features.ticket.application.input.GetTicketByIdInput;
import com.letraaletra.api.features.ticket.application.input.GetTicketsInput;
import com.letraaletra.api.features.ticket.application.input.ResolveTicketInput;
import com.letraaletra.api.features.ticket.application.output.CreateTicketOutput;
import com.letraaletra.api.features.ticket.application.output.FindTicketsByUserUsernameOutput;
import com.letraaletra.api.features.ticket.application.output.GetMyTicketsOutput;
import com.letraaletra.api.features.ticket.application.output.GetTicketByIdOutput;
import com.letraaletra.api.features.ticket.application.output.GetTicketsOutput;
import com.letraaletra.api.features.ticket.application.output.ResolveTicketOutput;
import com.letraaletra.api.features.ticket.application.usecase.CreateTicketUseCase;
import com.letraaletra.api.features.ticket.application.usecase.FindTicketsByUserUsernameUseCase;
import com.letraaletra.api.features.ticket.application.usecase.GetMyTicketsUseCase;
import com.letraaletra.api.features.ticket.application.usecase.GetTicketByIdUseCase;
import com.letraaletra.api.features.ticket.application.usecase.GetTicketsUseCase;
import com.letraaletra.api.features.ticket.application.usecase.ResolveTicketUseCase;
import com.letraaletra.api.features.ticket.domain.repository.FindTicket;
import com.letraaletra.api.features.ticket.domain.repository.TicketRepository;
import com.letraaletra.api.features.ticket.infrastructure.cache.CachedGetMyTicketsUseCase;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.port.TransactionalExecutorService;
import com.letraaletra.api.shared.application.usecase.TransactionalUseCase;
import com.letraaletra.api.shared.application.usecase.UseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Port Quarkus (CDI {@code @Produces}) do {@code TicketConfig} Spring (Fase 7, onda 2).
 */
@ApplicationScoped
public class TicketConfig {

    @Inject
    TransactionalExecutorService transactions;

    @Produces
    @ApplicationScoped
    public UseCase<CreateTicketInput, CreateTicketOutput> createTicketUseCase(
            TicketRepository ticketRepository,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new CreateTicketUseCase(ticketRepository, auditRecorder),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetMyTicketsInput, GetMyTicketsOutput> getMyTicketsUseCase(
            TicketRepository ticketRepository,
            CachePort cache
    ) {
        return new CachedGetMyTicketsUseCase(
                new TransactionalUseCase<>(
                        new GetMyTicketsUseCase(ticketRepository),
                        transactions
                ),
                cache
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetTicketByIdInput, GetTicketByIdOutput> getTicketByIdUseCase(
            FindTicket findTicket,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetTicketByIdUseCase(findTicket, adminChecker),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<GetTicketsInput, GetTicketsOutput> getTicketsUseCase(
            TicketRepository ticketRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new GetTicketsUseCase(ticketRepository, adminChecker),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<FindTicketsByUserUsernameInput, FindTicketsByUserUsernameOutput> findTicketsByUserUsernameUseCase(
            TicketRepository ticketRepository,
            AdminChecker adminChecker
    ) {
        return new TransactionalUseCase<>(
                new FindTicketsByUserUsernameUseCase(ticketRepository, adminChecker),
                transactions
        );
    }

    @Produces
    @ApplicationScoped
    public UseCase<ResolveTicketInput, ResolveTicketOutput> resolveTicketUseCase(
            TicketRepository ticketRepository,
            AdminChecker adminChecker,
            BusinessAuditRecorder auditRecorder
    ) {
        return new TransactionalUseCase<>(
                new ResolveTicketUseCase(ticketRepository, adminChecker, auditRecorder),
                transactions
        );
    }
}
