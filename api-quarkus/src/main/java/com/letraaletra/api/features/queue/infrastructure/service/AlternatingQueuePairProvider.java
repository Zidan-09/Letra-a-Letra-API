package com.letraaletra.api.features.queue.infrastructure.service;

import com.letraaletra.api.features.queue.application.port.QueuePairProvider;
import com.letraaletra.api.features.queue.domain.QueueMatch;
import com.letraaletra.api.features.queue.domain.QueueType;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * Port Quarkus (CDI) do {@code AlternatingQueuePairProvider} Spring (Fase 7, onda 4).
 * Alterna CASUAL/RANKING a cada chamada, com fallback para a outra fila.
 */
@ApplicationScoped
public class AlternatingQueuePairProvider implements QueuePairProvider {

    private QueueType next = QueueType.CASUAL;

    @Inject
    QueueRepository queueRepository;

    @Override
    public Optional<QueueMatch> get() {
        QueueType current = next;
        next = (next == QueueType.CASUAL)
                ? QueueType.RANKING
                : QueueType.CASUAL;

        Optional<QueueMatch> match = queueRepository.pollPair(current);

        return match.isPresent()
                ? match
                : queueRepository.pollPair(next);
    }
}
