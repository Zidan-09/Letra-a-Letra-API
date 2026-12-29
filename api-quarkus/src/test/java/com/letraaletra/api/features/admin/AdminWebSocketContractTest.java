package com.letraaletra.api.features.admin;

import com.letraaletra.api.features.admin.application.output.GetApplicationStatusOutput;
import com.letraaletra.api.features.admin.application.output.GetSystemStatusOutput;
import com.letraaletra.api.features.admin.application.port.AdminNotifier;
import com.letraaletra.api.features.admin.application.port.ApplicationStatusService;
import com.letraaletra.api.features.admin.application.port.SystemStatusService;
import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.admin.infrastructure.presentation.dto.response.MetricsWsResponse;
import com.letraaletra.api.features.admin.infrastructure.presentation.mapper.MetricsMapper;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.AuditService;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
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
import org.slf4j.event.Level;

import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Contrato WS da Fase 8 (/ws/admin, websockets-next): handshake sem token,
 * token invalido ou token de usuario -> 401; token admin -> frame METRICS
 * (~1s) e frame LOG ao gravar auditoria; logs em arquivo sob logs/admin
 * e logs/game (sifting por MDC) apos o uso.
 */
@QuarkusTest
@DisplayName("Admin WebSocket contract (Fase 8)")
class AdminWebSocketContractTest {

    @TestHTTPResource("/ws/admin")
    URL base;

    @Inject
    TokenService tokenService;

    @Inject
    AdminRepository adminRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    @Inject
    AdminNotifier adminNotifier;

    @Inject
    SystemStatusService systemStatusService;

    @Inject
    ApplicationStatusService applicationStatusService;

    @Inject
    AuditService auditService;

    private final ObjectMapper mapper = new ObjectMapper();

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private Admin persistedSuperAdmin(String password) {
        String s = suffix();
        Permissions permissions = new Permissions();
        for (PermissionKey key : PermissionKey.values()) {
            permissions.set(new Permission(key, Set.of(
                    PermissionAction.VIEW, PermissionAction.CREATE, PermissionAction.EDIT,
                    PermissionAction.DELETE, PermissionAction.TOGGLE)));
        }
        Admin admin = Admin.restore(UUID.randomUUID(), "adm-" + s,
                "adm-" + s + "@t.local", passwordService.hash(password), UUID.randomUUID(), true,
                permissions, LocalDateTime.now());
        adminRepository.save(admin);
        return admin;
    }

    private String adminToken(Admin admin) {
        return tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion());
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
                .addHeader("Origin", "http://localhost:5173")
                .onOpen(c -> client.open.complete(c))
                .onTextMessage((c, text) -> client.messages.add(text))
                .onClose((c, reason) -> client.closed.complete(reason))
                .onError((c, error) -> client.errors.add(String.valueOf(error)));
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

    private void expectHandshakeRejected(String path, String what) {
        try {
            connect(path);
            fail("handshake deveria ser rejeitado (401): " + what);
        } catch (Exception e) {
            assertTrue(String.valueOf(e).contains("401") || String.valueOf(e.getCause()).contains("401"),
                    "esperado 401 para " + what + ", obtido: " + e);
        }
    }

    private JsonNode awaitFrame(Client client, String event, long timeoutMs) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            for (String raw : client.messages) {
                try {
                    JsonNode node = mapper.readTree(raw);
                    if (event.equals(node.path("event").asText())) {
                        return node;
                    }
                } catch (Exception ignored) {
                }
            }
            Thread.sleep(25);
        }
        fail("frame " + event + " nao chegou; recebidos: " + client.messages + " errors=" + client.errors);
        return null;
    }

    @Test
    @DisplayName("handshake sem token / token invalido / token de usuario -> 401")
    void handshakeRejectsNonAdmin() {
        expectHandshakeRejected("/ws/admin", "sem token");
        expectHandshakeRejected("/ws/admin?token=garbage", "token invalido");

        User user = User.create("wu" + suffix(), "wu" + suffix() + "@t.local",
                passwordService.hash("pw-" + suffix()), null);
        userRepository.save(user);
        String userToken = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());
        expectHandshakeRejected("/ws/admin?token=" + userToken, "token de usuario");
    }

    @Test
    @DisplayName("token admin -> frame METRICS (~1s) com application+system; LOG ao auditar")
    void adminReceivesMetricsAndLogs() throws Exception {
        Admin admin = persistedSuperAdmin("pw-" + suffix());
        Client client = connect("/ws/admin?token=" + adminToken(admin));
        try {
            JsonNode metrics = awaitFrame(client, "METRICS", 5000);
            assertTrue(metrics.has("application"), metrics.toString());
            assertTrue(metrics.has("system"), metrics.toString());
            JsonNode system = metrics.get("system");
            assertEquals("UP", system.get("health").asText(), metrics.toString());
            assertTrue(system.has("cpu") && system.has("memory")
                    && system.has("storage") && system.has("uptime"), metrics.toString());

            // auditoria admin grava arquivo + empurra frame LOG ao painel
            auditService.admin(Level.INFO, "Fase8Probe {}", "ok");
            JsonNode log = awaitFrame(client, "LOG", 5000);
            assertTrue(String.valueOf(log.get("log")).contains("Fase8Probe"), log.toString());

            // entrega direta via AdminNotifier (metrics + console)
            MetricsWsResponse dto = MetricsMapper.toResponse(
                    systemStatusService.handle(), applicationStatusService.handle());
            adminNotifier.updateMetrics(dto);
            JsonNode pushed = awaitFrame(client, "METRICS", 5000);
            assertNotNull(pushed);
        } finally {
            client.connection.closeAndAwait();
        }
    }

    @Test
    @DisplayName("status services: application conta usuarios; system reporta health UP e memoria")
    void statusServices() {
        GetApplicationStatusOutput app = applicationStatusService.handle();
        assertTrue(app.users() >= 0, app.toString());
        assertTrue(app.usersOnline() >= 0, app.toString());
        assertTrue(app.games() >= 0, app.toString());

        GetSystemStatusOutput sys = systemStatusService.handle();
        assertEquals("UP", sys.health(), sys.toString());
        assertTrue(sys.memory() != null && sys.memory().max() > 0, sys.toString());
        assertTrue(sys.cpu() != null, sys.toString());
        assertTrue(sys.storage() != null && sys.storage().total() > 0, sys.toString());
    }

    @Test
    @DisplayName("logs: AUDIT_ADMIN em logs/admin/latest.log; AUDIT_GAME siftado por MDC")
    void auditLogsWrittenToFiles() throws Exception {
        String marker = "Fase8FileProbe-" + suffix();
        auditService.admin(Level.INFO, "{} admin-file", marker);
        auditService.game(UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                Level.INFO, "{} game-file", marker);

        Path adminLog = Paths.get("logs", "admin", "latest.log");
        Path gameLogRoot = Paths.get("logs", "game");
        assertTrue(Files.exists(adminLog), "logs/admin/latest.log nao existe");
        String adminContent = Files.readString(adminLog);
        assertTrue(adminContent.contains(marker), "marker ausente em logs/admin/latest.log");

        boolean gameFound = false;
        if (Files.exists(gameLogRoot)) {
            try (var stream = Files.walk(gameLogRoot)) {
                for (Path p : (Iterable<Path>) stream.filter(Files::isRegularFile)::iterator) {
                    if (Files.readString(p).contains(marker)) {
                        gameFound = true;
                        break;
                    }
                }
            }
        }
        assertTrue(gameFound, "marker ausente em logs/game (sifting)");
    }
}
