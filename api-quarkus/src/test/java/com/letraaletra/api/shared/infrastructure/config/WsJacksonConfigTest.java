package com.letraaletra.api.shared.infrastructure.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.MatchStartedResponse;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response.MatchSuccessResponse;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response.RankSuccessResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * O protocolo WS documenta Instant como ISO-8601 (preparationDeadline,
 * startAt, turnEndsAt). Sem WRITE_DATES_AS_TIMESTAMPS=false o Jackson emite
 * epoch numerico, divergindo do Spring.
 */
@DisplayName("WsJacksonConfig (datas WS em ISO-8601)")
class WsJacksonConfigTest {

    private final ObjectMapper mapper = new WsJacksonConfig().wsObjectMapper();

    @Test
    @DisplayName("FOUNDED serializa preparationDeadline em ISO-8601")
    void foundedSerializesDeadlineAsIso() throws Exception {
        Instant deadline = Instant.parse("2027-01-01T12:00:30Z");
        var response = new MatchSuccessResponse(
                MatchmakingStatus.FOUNDED, null, "game-1", deadline, null);

        JsonNode node = mapper.readTree(mapper.writeValueAsString(response));

        assertTrue(node.get("preparationDeadline").isTextual(), node.toString());
        assertEquals(deadline.toString(), node.get("preparationDeadline").asText());
        assertTrue(node.get("turnEndsAt").isNull(), node.toString());
        assertFalse(node.toString().contains("1798"), node.toString());
    }

    @Test
    @DisplayName("START serializa startAt em ISO-8601")
    void startedSerializesStartAtAsIso() throws Exception {
        Instant startAt = Instant.parse("2027-01-01T12:00:00Z");

        JsonNode node = mapper.readTree(mapper.writeValueAsString(
                new MatchStartedResponse("game-1", startAt)));

        assertTrue(node.get("startAt").isTextual(), node.toString());
        assertEquals(startAt.toString(), node.get("startAt").asText());
    }

    @Test
    @DisplayName("ranking FOUNDED tambem serializa preparationDeadline em ISO-8601")
    void rankingFoundedSerializesDeadlineAsIso() throws Exception {
        Instant deadline = Instant.parse("2027-01-01T12:00:30Z");
        var response = new RankSuccessResponse(
                MatchmakingStatus.FOUNDED, null, "game-1", deadline, null);

        JsonNode node = mapper.readTree(mapper.writeValueAsString(response));

        assertTrue(node.get("preparationDeadline").isTextual(), node.toString());
        assertEquals(deadline.toString(), node.get("preparationDeadline").asText());
    }
}
