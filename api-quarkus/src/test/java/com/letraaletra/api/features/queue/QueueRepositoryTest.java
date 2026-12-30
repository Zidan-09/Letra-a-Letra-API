package com.letraaletra.api.features.queue;

import com.letraaletra.api.features.queue.application.port.QueuePairProvider;
import com.letraaletra.api.features.queue.domain.OnlineUser;
import com.letraaletra.api.features.queue.domain.QueueMatch;
import com.letraaletra.api.features.queue.domain.QueueType;
import com.letraaletra.api.features.queue.infrastructure.persistence.InMemoryQueueRepository;
import com.letraaletra.api.features.queue.infrastructure.service.AlternatingQueuePairProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Port dos testes de fila (lal-core) para a onda 4: repositorio em memoria e
 * provedor alternante, sem CDI (instancias novas).
 */
@DisplayName("Queue em memoria (onda 4, Fase 7)")
class QueueRepositoryTest {

    private OnlineUser user(String session) {
        return new OnlineUser(UUID.randomUUID(), session);
    }

    @Test
    @DisplayName("add/onQueue/remove por userId; dedupe por usuario")
    void addRemoveAndDedupe() {
        InMemoryQueueRepository repository = new InMemoryQueueRepository();
        OnlineUser a = user("s-a");
        OnlineUser b = user("s-b");

        repository.add(QueueType.CASUAL, a);
        assertTrue(repository.onQueue(a.userId()));

        // mesmo usuario em outra fila nao duplica
        repository.add(QueueType.RANKING, a);
        assertTrue(repository.pollPair(QueueType.RANKING).isEmpty());
        assertTrue(repository.pollPair(QueueType.CASUAL).isEmpty());

        repository.add(QueueType.CASUAL, b);
        Optional<QueueMatch> match = repository.pollPair(QueueType.CASUAL);
        assertTrue(match.isPresent());
        assertEquals(a, match.get().pair().first());
        assertEquals(b, match.get().pair().second());
        assertEquals(QueueType.CASUAL, match.get().type());
        assertFalse(repository.onQueue(a.userId()));
        assertFalse(repository.onQueue(b.userId()));

        repository.add(QueueType.CASUAL, a);
        repository.remove(a.userId());
        assertFalse(repository.onQueue(a.userId()));
        repository.remove(a.userId());
    }

    @Test
    @DisplayName("updateSession preserva fila, posicao FIFO e expoe a nova sessao via findOnQueue")
    void updateSessionPreservesPositionAndType() {
        InMemoryQueueRepository repository = new InMemoryQueueRepository();
        OnlineUser a = user("s-a-old");
        OnlineUser b = user("s-b");
        OnlineUser c = user("s-c");

        repository.add(QueueType.CASUAL, a);
        repository.add(QueueType.CASUAL, b);
        repository.add(QueueType.CASUAL, c);

        assertEquals("s-a-old", repository.findOnQueue(a.userId()).orElseThrow().session());
        assertTrue(repository.updateSession(a.userId(), "s-a-new"));
        assertEquals("s-a-new", repository.findOnQueue(a.userId()).orElseThrow().session());

        // destaque: A manteve a cabeca da fila (posicao 0)
        Optional<QueueMatch> match = repository.pollPair(QueueType.CASUAL);
        assertTrue(match.isPresent());
        assertEquals(a.userId(), match.get().pair().first().userId());
        assertEquals("s-a-new", match.get().pair().first().session());
        assertEquals(b.userId(), match.get().pair().second().userId());
        assertTrue(repository.onQueue(c.userId()));

        // usuario fora da fila: nao atualiza
        assertFalse(repository.updateSession(b.userId(), "x"));
        assertTrue(repository.findOnQueue(b.userId()).isEmpty());
    }

    @Test
    @DisplayName("pollPair com menos de 2 na fila volta vazio e preserva a fila")
    void pollPairWithLessThanTwo() {
        InMemoryQueueRepository repository = new InMemoryQueueRepository();
        OnlineUser a = user("s-a");

        assertTrue(repository.pollPair(QueueType.CASUAL).isEmpty());

        repository.add(QueueType.CASUAL, a);
        assertTrue(repository.pollPair(QueueType.CASUAL).isEmpty());
        assertTrue(repository.onQueue(a.userId()));
    }

    @Test
    @DisplayName("provedor alterna CASUAL/RANKING com fallback para a outra fila")
    void alternatingProviderFallsBack() {
        InMemoryQueueRepository repository = new InMemoryQueueRepository();
        AlternatingQueuePairProvider provider = new AlternatingQueuePairProvider();
        try {
            var field = AlternatingQueuePairProvider.class.getDeclaredField("queueRepository");
            field.setAccessible(true);
            field.set(provider, repository);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }

        OnlineUser a1 = user("a1");
        OnlineUser a2 = user("a2");
        OnlineUser r1 = user("r1");
        OnlineUser r2 = user("r2");

        repository.add(QueueType.RANKING, r1);
        repository.add(QueueType.RANKING, r2);

        // 1a chamada: tenta CASUAL (vazia), cai para RANKING
        Optional<QueueMatch> first = provider.get();
        assertTrue(first.isPresent());
        assertEquals(QueueType.RANKING, first.get().type());

        repository.add(QueueType.CASUAL, a1);
        repository.add(QueueType.CASUAL, a2);

        // 2a chamada: alterna para CASUAL (proxima), encontra o par
        Optional<QueueMatch> second = provider.get();
        assertTrue(second.isPresent());
        assertEquals(QueueType.CASUAL, second.get().type());

        assertTrue(provider.get().isEmpty());
    }
}
