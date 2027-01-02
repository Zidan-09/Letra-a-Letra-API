package com.letraaletra.api.features.game.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Preparation (handshake)")
class PreparationTest {

    @Test
    @DisplayName("markReady e idempotente e allPlayersReady so com todos")
    void markReadyIdempotent() {
        Preparation preparation = new Preparation(Instant.now().plusSeconds(30));
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        assertTrue(preparation.markReady(a));
        assertFalse(preparation.markReady(a));
        assertFalse(preparation.allPlayersReady(List.of(a, b)));

        assertTrue(preparation.markReady(b));
        assertTrue(preparation.allPlayersReady(List.of(a, b)));
    }

    @Test
    @DisplayName("isExpired respeita o deadline")
    void isExpiredRespectsDeadline() {
        Instant deadline = Instant.now().minusSeconds(1);
        Preparation preparation = new Preparation(deadline);

        assertTrue(preparation.isExpired(Instant.now()));
        assertFalse(new Preparation(Instant.now().plusSeconds(30)).isExpired(Instant.now()));
    }
}
