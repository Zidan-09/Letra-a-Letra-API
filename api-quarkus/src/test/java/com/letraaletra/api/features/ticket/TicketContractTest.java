package com.letraaletra.api.features.ticket;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Contrato HTTP da onda 2 da Fase 7 (feature ticket) contra o Postgres real:
 * criar ticket (usuario), listar meus tickets, buscar por id (dono/admin),
 * listar admin com filtros, buscar por username e resolver (com e sem body).
 */
@QuarkusTest
@DisplayName("Ticket contract (onda 2, Fase 7)")
class TicketContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    UserRepository userRepository;

    @Inject
    AdminRepository adminRepository;

    @Inject
    PasswordService passwordService;

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private Permissions allPermissions() {
        Permissions permissions = new Permissions();
        for (PermissionKey key : PermissionKey.values()) {
            permissions.set(new Permission(key, Set.of(
                    PermissionAction.VIEW, PermissionAction.CREATE, PermissionAction.EDIT,
                    PermissionAction.DELETE, PermissionAction.TOGGLE)));
        }
        return permissions;
    }

    private Admin persistedSuperAdmin() {
        String s = suffix();
        Admin admin = Admin.restore(UUID.randomUUID(), "adm-" + s,
                "adm-" + s + "@t.local", passwordService.hash("pw-" + s), UUID.randomUUID(), true,
                allPermissions(), LocalDateTime.now());
        adminRepository.save(admin);
        return admin;
    }

    private User persistedUser(String username, String password) {
        User user = User.create(username, username + "@t.local", passwordService.hash(password), null);
        userRepository.save(user);
        return user;
    }

    private String userToken(User user) {
        return tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());
    }

    private String adminToken(Admin admin) {
        return tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion());
    }

    private void assertSuccessEnvelope(Response response) {
        assertEquals(Boolean.TRUE, response.jsonPath().getBoolean("success"));
    }

    private String createTicket(String userTok, String subject) {
        Response res = given()
                .header("Authorization", "Bearer " + userTok)
                .contentType("application/json")
                .body(Map.of(
                        "category", TicketCategory.BUG.name(),
                        "subject", subject,
                        "description", "Descricao detalhada do problema reportado."))
                .when().post("/ticket")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.ticket.ticketId", notNullValue())
                .body("data.ticket.status", equalTo("PENDING"))
                .body("data.ticket.category", equalTo("BUG"))
                .extract().response();
        assertSuccessEnvelope(res);
        return res.jsonPath().getString("data.ticket.ticketId");
    }

    @Test
    @DisplayName("POST /ticket cria (PENDING); GET /ticket/my lista; GET /ticket/{id} do dono retorna")
    void createMyAndById() {
        String s = suffix();
        User user = persistedUser("tkt" + s, "pw-" + s);
        String tok = userToken(user);
        String ticketId = createTicket(tok, "Problema " + s);

        given()
                .header("Authorization", "Bearer " + tok)
                .when().get("/ticket/my?page=0&size=20")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.ticketId", hasItem(ticketId))
                .body("data.content.subject", hasItem("Problema " + s));

        given()
                .header("Authorization", "Bearer " + tok)
                .when().get("/ticket/" + ticketId)
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.ticketId", equalTo(ticketId))
                .body("data.userId", equalTo(user.getUserId().toString()))
                .body("data.status", equalTo("PENDING"));
    }

    @Test
    @DisplayName("GET /admin/ticket lista com filtros status/category/userId; por username encontra")
    void adminListFiltersAndUsername() {
        String s = suffix();
        User user = persistedUser("tkx" + s, "pw-" + s);
        String tok = userToken(user);
        String ticketId = createTicket(tok, "Assunto admin " + s);

        Admin admin = persistedSuperAdmin();
        String adm = adminToken(admin);

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/admin/ticket?status=PENDING&userId=" + user.getUserId() + "&page=0&size=20")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.ticketId", hasItem(ticketId));

        // filtro que nao casa -> vazio (sem afirmar pagina 0 global)
        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/admin/ticket?status=RESOLVED&userId=" + user.getUserId())
                .then()
                .statusCode(200)
                .body("data.totalElements", equalTo(0));

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/admin/ticket/user/username/" + user.getUsername())
                .then()
                .statusCode(200)
                .body("data.content.ticketId", hasItem(ticketId))
                .body("data.content.username", hasItem(user.getUsername()));
    }

    @Test
    @DisplayName("PATCH /admin/ticket/{id}/resolve resolve com nota e sem body (null-safe)")
    void resolveWithAndWithoutBody() {
        String s = suffix();
        User user = persistedUser("trs" + s, "pw-" + s);
        String tok = userToken(user);
        String ticketId = createTicket(tok, "Para resolver " + s);

        Admin admin = persistedSuperAdmin();
        String adm = adminToken(admin);

        given()
                .header("Authorization", "Bearer " + adm)
                .contentType("application/json")
                .body(Map.of("resolutionNote", "Corrigido em " + s))
                .when().patch("/admin/ticket/" + ticketId + "/resolve")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.ticket.status", equalTo("RESOLVED"))
                .body("data.ticket.resolutionNote", equalTo("Corrigido em " + s))
                .body("data.ticket.resolvedByAdminId", equalTo(admin.getId().toString()));

        // segundo ticket: resolve SEM body (request null) tambem funciona
        String ticket2 = createTicket(tok, "Sem nota " + s);
        given()
                .header("Authorization", "Bearer " + adm)
                .contentType("application/json")
                .when().patch("/admin/ticket/" + ticket2 + "/resolve")
                .then()
                .statusCode(200)
                .body("data.ticket.status", equalTo("RESOLVED"));

        // dono ve o ticket resolvido
        given()
                .header("Authorization", "Bearer " + tok)
                .when().get("/ticket/" + ticketId)
                .then()
                .statusCode(200)
                .body("data.status", equalTo("RESOLVED"));
    }

    @Test
    @DisplayName("validacao: subject curto -> 400 INVALID_REQUEST")
    void validationIs400() {
        String s = suffix();
        User user = persistedUser("tvv" + s, "pw-" + s);

        given()
                .header("Authorization", "Bearer " + userToken(user))
                .contentType("application/json")
                .body(Map.of(
                        "category", "BUG",
                        "subject", "abc",
                        "description", "Descricao com tamanho suficiente."))
                .when().post("/ticket")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("sem token: POST /ticket -> 401 vazio; token de usuario em /admin/ticket -> 403")
    void authParity() {
        given()
                .contentType("application/json")
                .body(Map.of("category", "BUG", "subject", "Sem token", "description", "Descricao sem autenticacao."))
                .when().post("/ticket")
                .then()
                .statusCode(401)
                .body(equalTo(""));

        String s = suffix();
        User user = persistedUser("tfb" + s, "pw-" + s);
        given()
                .header("Authorization", "Bearer " + userToken(user))
                .when().get("/admin/ticket")
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName("GET /ticket/my clampa size>50 para 50")
    void myTicketsClampSize() {
        String s = suffix();
        User user = persistedUser("tcl" + s, "pw-" + s);

        given()
                .header("Authorization", "Bearer " + userToken(user))
                .when().get("/ticket/my?size=999")
                .then()
                .statusCode(200)
                .body("data.size", equalTo(50));
    }
}
