package com.letraaletra.api.features.game;

import com.letraaletra.api.features.game.domain.board.position.Position;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.features.player.domain.effect.BlindEffect;
import com.letraaletra.api.features.player.domain.effect.DetectTrapsEffect;
import com.letraaletra.api.features.player.domain.effect.FreezeEffect;
import com.letraaletra.api.features.player.domain.effect.ImmunityEffect;
import com.letraaletra.api.features.player.domain.effect.PlayerEffect;
import com.letraaletra.api.features.player.domain.effect.SpyEffect;
import com.letraaletra.api.features.queue.domain.repository.QueueRepository;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import io.quarkus.websockets.next.CloseReason;
import io.quarkus.websockets.next.WebSocketClientConnection;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Contrato WS da onda 5 da Fase 7 (/ws/game, websockets-next):
 * handshake sem/invalido token = 200 sem frames; tipo desconhecido = frame
 * ERROR generico; join/exit de matchmaking = frames SEARCHING/USER_LEFT_QUEUE;
 * sessao unica fecha a anterior.
 */
@QuarkusTest
@DisplayName("Game WebSocket contract (onda 5, Fase 7)")
class GameWebSocketContractTest {

    @TestHTTPResource("/ws/game")
    URL base;

    @Inject
    TokenService tokenService;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    @Inject
    QueueRepository queueRepository;

    private final ObjectMapper mapper = new ObjectMapper();

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private User persistedUser(String username) {
        User user = User.create(username, username + "@t.local", passwordService.hash("pw-" + suffix()), null);
        userRepository.save(user);
        return user;
    }

    private String token(User user) {
        return tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());
    }

    private String wsUri(String path) {
        String b = base.toString();
        int schemeEnd = b.indexOf("://");
        String after = b.substring(schemeEnd + 3);
        int slash = after.indexOf('/');
        String hostPort = slash >= 0 ? after.substring(0, slash) : after;
        return "ws://" + hostPort + path;
    }

    private Client connect(String path) {
        Client client = new Client();
        BasicWebSocketConnector connector = BasicWebSocketConnector.create()
                .baseUri(URI.create(wsUri(path)))
                .onOpen(c -> client.open.complete(c))
                .onTextMessage((c, text) -> client.messages.add(text))
                .onClose((c, reason) -> client.closed.complete(reason))
                .onError((c, error) -> client.errors.add(error.toString()));
        WebSocketClientConnection connection = connector.connectAndAwait();
        client.connection = connection;
        client.open.complete(connection);
        return client;
    }

    private static final class Client {
        final CompletableFuture<WebSocketClientConnection> open = new CompletableFuture<>();
        final CompletableFuture<CloseReason> closed = new CompletableFuture<>();
        final List<String> messages = new CopyOnWriteArrayList<>();
        final List<String> errors = new CopyOnWriteArrayList<>();
        volatile WebSocketClientConnection connection;
    }

    private JsonNode awaitFrame(Client client, int index, long timeoutMs) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (client.messages.size() > index) {
                return mapper.readTree(client.messages.get(index));
            }
            Thread.sleep(25);
        }
        fail("frame " + index + " nao chegou; recebidos: " + client.messages + " errors=" + client.errors);
        return null;
    }

    private void awaitTrue(java.util.function.BooleanSupplier condition, long timeoutMs, String what) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        fail("timeout esperando: " + what);
    }

    @Test
    @DisplayName("efeitos de jogador serializam no payload WS (regressao pos-Fase 13: native sem reflection)")
    void playerEffectsSerialize() throws Exception {
        ObjectMapper wsMapper = jakarta.enterprise.inject.spi.CDI.current()
                .select(ObjectMapper.class, jakarta.enterprise.inject.literal.NamedLiteral.of("wsObjectMapper"))
                .get();

        DetectTrapsEffect detectTraps = new DetectTrapsEffect();
        detectTraps.setTraps(List.of(new Position(1, 2), new Position(3, 4)));

        Map<String, PlayerEffect> effects = Map.of(
                "blind", new BlindEffect(),
                "detectTraps", detectTraps,
                "freeze", new FreezeEffect(),
                "immunity", new ImmunityEffect(),
                "spy", new SpyEffect(new Position(5, 6)));

        for (var entry : effects.entrySet()) {
            JsonNode node = wsMapper.readTree(wsMapper.writeValueAsString(entry.getValue()));
            assertNotNull(node.get("duration"), entry.getKey() + ": " + node);
            assertTrue(node.get("duration").asInt() > 0, entry.getKey() + ": " + node);
        }

        JsonNode detectNode = wsMapper.readTree(wsMapper.writeValueAsString(detectTraps));
        assertEquals(2, detectNode.get("traps").size(), detectNode.toString());
        JsonNode spyNode = wsMapper.readTree(wsMapper.writeValueAsString(new SpyEffect(new Position(5, 6))));
        assertEquals(5, spyNode.get("position").get("x").asInt(), spyNode.toString());
        assertEquals(6, spyNode.get("position").get("y").asInt(), spyNode.toString());
    }

    @Test
    @DisplayName("handshake sem token / token invalido: 200, 0 frames apos enviar frame")
    void handshakeParityWithoutToken() throws Exception {
        Client noToken = connect("/ws/game");
        assertNotNull(noToken.connection);
        noToken.connection.sendTextAndAwait("{\"type\":\"MATCHMAKING_GAME\",\"gameMode\":\"NORMAL\"}");
        Thread.sleep(500);
        assertTrue(noToken.messages.isEmpty(), "sem userId frames devem ser descartados: " + noToken.messages);
        noToken.connection.closeAndAwait();

        Client bad = connect("/ws/game?token=garbage");
        bad.connection.sendTextAndAwait("{\"type\":\"MATCHMAKING_GAME\",\"gameMode\":\"NORMAL\"}");
        Thread.sleep(500);
        assertTrue(bad.messages.isEmpty(), "token invalido: " + bad.messages);
        bad.connection.closeAndAwait();
    }

    @Test
    @DisplayName("tipo desconhecido com token valido -> frame ERROR generico com eventId")
    void unknownTypeReturnsErrorFrame() throws Exception {
        User user = persistedUser("wu" + suffix());
        Client client = connect("/ws/game?token=" + token(user));
        try {
            client.connection.sendTextAndAwait("{\"type\":\"UNKNOWN_THING\",\"payload\":\"x\"}");
            JsonNode frame = awaitFrame(client, 0, 5000);
            assertEquals("ERROR", frame.get("event").asText(), frame.toString());
            assertEquals("an unexpected internal server error occurred", frame.get("message").asText(), frame.toString());
            assertNotNull(frame.get("eventId"), frame.toString());
        } finally {
            client.connection.closeAndAwait();
        }
    }

    @Test
    @DisplayName("join/exit matchmaking: SEARCHING e USER_LEFT_QUEUE; sessao unica fecha a anterior")
    void matchmakingJoinExitAndSingleSession() throws Exception {
        User user = persistedUser("wm" + suffix());
        String token = token(user);

        Client first = connect("/ws/game?token=" + token);
        try {
            first.connection.sendTextAndAwait("{\"type\":\"MATCHMAKING_GAME\",\"gameMode\":\"NORMAL\"}");
            JsonNode searching = awaitFrame(first, 0, 5000);
            assertEquals("MATCHMAKING_GAME", searching.get("event").asText(), searching.toString());
            assertEquals(MatchmakingStatus.SEARCHING.name(), searching.get("status").asText(), searching.toString());
            assertNotNull(searching.get("eventId"));
            awaitTrue(() -> queueRepository.onQueue(user.getUserId()), 3000, "usuario na fila casual");

            // segunda conexao do mesmo usuario fecha a primeira. Correcao
            // pos-Fase 13 (bug "infinitamente na fila"): o @OnClose da sessao
            // antiga NAO pode tirar da fila quem ja reconectou — a sessao da
            // fila e atualizada para a nova conexao (ReconnectUseCase), e o
            // usuario permanece na fila com a sessao vigente.
            Client second = connect("/ws/game?token=" + token);
            try {
                awaitTrue(() -> first.closed.isDone(), 5000, "primeira sessao fechada pela segunda");
                awaitTrue(() -> queueRepository.findOnQueue(user.getUserId())
                                .map(queued -> !queued.session().equals(first.connection.id()))
                                .orElse(false),
                        3000, "sessao da fila atualizada apos reconexao");
                assertTrue(queueRepository.onQueue(user.getUserId()),
                        "usuario deve PERMANECER na fila apos reconexao (sessao substituida)");

                // rejoin na nova sessao (ainda na fila) -> sai explicitamente
                second.connection.sendTextAndAwait("{\"type\":\"MATCHMAKING_GAME\",\"gameMode\":\"NORMAL\"}");
                JsonNode searching2 = awaitFrame(second, 0, 5000);
                assertEquals("ERROR", searching2.get("event").asText(), searching2.toString());

                second.connection.sendTextAndAwait("{\"type\":\"EXIT_MATCHMAKING\"}");
                JsonNode left = awaitFrame(second, 1, 5000);
                assertEquals("EXIT_MATCHMAKING", left.get("event").asText(), left.toString());
                awaitTrue(() -> !queueRepository.onQueue(user.getUserId()), 3000, "usuario fora da fila apos exit");
            } finally {
                second.connection.closeAndAwait();
            }
        } finally {
            if (!first.closed.isDone()) {
                first.connection.closeAndAwait();
            }
        }
    }

    @Test
    @DisplayName("join/exit ranking: SEARCHING e USER_LEFT_QUEUE")
    void rankingJoinExit() throws Exception {
        User user = persistedUser("wr" + suffix());
        Client client = connect("/ws/game?token=" + token(user));
        try {
            client.connection.sendTextAndAwait("{\"type\":\"RANKING_GAME\"}");
            JsonNode searching = awaitFrame(client, 0, 5000);
            assertEquals("RANKING_GAME", searching.get("event").asText(), searching.toString());
            assertEquals(MatchmakingStatus.SEARCHING.name(), searching.get("status").asText(), searching.toString());

            client.connection.sendTextAndAwait("{\"type\":\"EXIT_RANKING\"}");
            JsonNode left = awaitFrame(client, 1, 5000);
            assertEquals("EXIT_RANKING", left.get("event").asText(), left.toString());
        } finally {
            client.connection.closeAndAwait();
        }
    }
}
