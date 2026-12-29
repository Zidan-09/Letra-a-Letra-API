package com.letraaletra.api.features.user;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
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
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contrato HTTP da onda 1 da Fase 7 (feature user, 17 endpoints) contra o
 * Postgres real: envelope, status, paginacao sanitizada, fluxo de reset
 * (codigo fixo 123456 no profile test), tokens de admin persistidos e
 * paridade 401/403 com corpo vazio da Fase 0.
 *
 * <p>Tambem e a verificacao empirica de que o principal
 * ({@link com.letraaletra.api.shared.infrastructure.config.JwtPrincipalIdentityAccessor})
 * alcanca os resources {@code @Blocking} em worker threads.
 */
@QuarkusTest
@DisplayName("User contract (onda 1, Fase 7)")
class UserContractTest {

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

    private void assertSuccessEnvelope(Response response) {
        assertEquals(Boolean.TRUE, response.jsonPath().getBoolean("success"));
    }

    /** Admin com todas as permissões (equivalente ao super_admin da E2E). */
    private Admin persistedAdminWithAllPermissions() {
        String s = suffix();
        Permissions permissions = new Permissions();
        for (PermissionKey key : PermissionKey.values()) {
            permissions.set(new Permission(key, Set.of(
                    PermissionAction.VIEW, PermissionAction.CREATE, PermissionAction.EDIT,
                    PermissionAction.DELETE, PermissionAction.TOGGLE)));
        }
        Admin admin = Admin.restore(UUID.randomUUID(), "adm-" + s,
                "adm-" + s + "@t.local", passwordService.hash("pw-" + s), UUID.randomUUID(), true,
                permissions, LocalDateTime.now());
        adminRepository.save(admin);
        return admin;
    }

    private String adminToken(Admin admin) {
        return tokenService.generateAdminToken(admin.getId(), admin.getTokenVersion());
    }

    private User persistedUser(String username, String password) {
        User user = User.create(username, username + "@t.local", passwordService.hash(password), null);
        userRepository.save(user);
        return user;
    }

    // ------------------------------------------------------------------
    // Create + auth + refresh + logout
    // ------------------------------------------------------------------

    @Test
    @DisplayName("POST /user cria (201) e POST /user/auth autentica (200)")
    void createThenAuth() {
        String s = suffix();
        String email = "cu-" + s + "@t.local";
        String password = "pw-" + s;

        Response created = given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", password))
                .when().post("/user")
                .then()
                .statusCode(201)
                .body("success", equalTo(true))
                .body("data.id", notNullValue())
                .body("data.nickname", notNullValue())
                .extract().response();
        assertSuccessEnvelope(created);

        given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", "wrong-pass"))
                .when().post("/user/auth")
                .then()
                .statusCode(401);

        Response auth = given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", password))
                .when().post("/user/auth")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.id", equalTo(created.jsonPath().getString("data.id")))
                .body("data.token", notNullValue())
                .body("data.refreshToken", notNullValue())
                .extract().response();

        String token = auth.jsonPath().getString("data.token");
        assertTrue(token != null && !token.isBlank());

        // refresh rotaciona o refreshToken (access token pode vir identico
        // no mesmo segundo: tokenVersion nao muda no refresh)
        String refreshToken = auth.jsonPath().getString("data.refreshToken");
        Response refreshed = given()
                .contentType("application/json")
                .body(Map.of("refreshToken", refreshToken))
                .when().post("/user/auth/refresh")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.token", notNullValue())
                .body("data.refreshToken", notNullValue())
                .body("data.id", equalTo(created.jsonPath().getString("data.id")))
                .extract().response();
        assertNotEquals(refreshToken, refreshed.jsonPath().getString("data.refreshToken"));

        // logout revoga a sessao de refresh (o access token stateless segue
        // valido ate expirar — paridade com o Spring); o refreshToken morre.
        String newToken = refreshed.jsonPath().getString("data.token");
        given()
                .header("Authorization", "Bearer " + newToken)
                .contentType("application/json")
                .when().post("/user/auth/logout")
                .then()
                .statusCode(204);

        // apos logout: refreshToken antigo nao renova mais (401), mas o
        // access token stateless continua valido (paridade com o Spring).
        given()
                .contentType("application/json")
                .body(Map.of("refreshToken", refreshed.jsonPath().getString("data.refreshToken")))
                .when().post("/user/auth/refresh")
                .then()
                .statusCode(401);

        given()
                .header("Authorization", "Bearer " + newToken)
                .when().get("/user/me")
                .then()
                .statusCode(200);
    }

    @Test
    @DisplayName("POST /user/auth/refresh com token invalido -> 401 INVALID_TOKEN")
    void refreshWithInvalidTokenIs401() {
        given()
                .contentType("application/json")
                .body(Map.of("refreshToken", "invalid-" + suffix()))
                .when().post("/user/auth/refresh")
                .then()
                .statusCode(401)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("POST /user com email duplicado -> 409")
    void createDuplicateEmailIs409() {
        String s = suffix();
        String email = "dup-" + s + "@t.local";
        given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", "pw-" + s))
                .when().post("/user")
                .then()
                .statusCode(201);

        given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", "pw-" + s))
                .when().post("/user")
                .then()
                .statusCode(409);
    }

    // ------------------------------------------------------------------
    // Reset de senha (codigo fixo 123456 no %test)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("forgot/verify/reset: codigo 123456 funciona, invalido e reutilizado -> 400")
    void passwordResetFlow() {
        String s = suffix();
        String username = "rst" + s;
        User user = persistedUser(username, "old-" + s);
        String email = user.getEmail();
        String newPassword = "new-" + s;

        // forgot (204) — tambem 204 para email desconhecido (sem enumeracao)
        given()
                .contentType("application/json")
                .body(Map.of("email", email))
                .when().post("/user/auth/forgot-password")
                .then()
                .statusCode(204);

        given()
                .contentType("application/json")
                .body(Map.of("email", "unknown-" + s + "@t.local"))
                .when().post("/user/auth/forgot-password")
                .then()
                .statusCode(204);

        // codigo invalido -> 400 INVALID_RESET_CODE
        given()
                .contentType("application/json")
                .body(Map.of("email", email, "code", "999999"))
                .when().post("/user/auth/verify-reset-code")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_RESET_CODE"));

        // codigo fixo do profile test
        given()
                .contentType("application/json")
                .body(Map.of("email", email, "code", "123456"))
                .when().post("/user/auth/verify-reset-code")
                .then()
                .statusCode(204);

        // reset
        given()
                .contentType("application/json")
                .body(Map.of("email", email, "newPassword", newPassword, "code", "123456"))
                .when().post("/user/auth/reset-password")
                .then()
                .statusCode(204);

        // reutilizacao -> 400
        given()
                .contentType("application/json")
                .body(Map.of("email", email, "newPassword", "reuse-" + s, "code", "123456"))
                .when().post("/user/auth/reset-password")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_RESET_CODE"));

        // login com a nova senha funciona; com a antiga nao
        given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", newPassword))
                .when().post("/user/auth")
                .then()
                .statusCode(200)
                .body("data.token", notNullValue());

        given()
                .contentType("application/json")
                .body(Map.of("email", email, "password", "old-" + s))
                .when().post("/user/auth")
                .then()
                .statusCode(401);
    }

    // ------------------------------------------------------------------
    // Perfil, listagem e busca (principal em worker thread + paginacao)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("GET /user/me retorna o perfil do principal")
    void getMyProfileReturnsPrincipal() {
        String s = suffix();
        User user = persistedUser("me" + s, "pw-" + s);
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        Response res = given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user/me")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.user.userId", equalTo(user.getUserId().toString()))
                .body("data.user.email", equalTo(user.getEmail()))
                .extract().response();
        assertSuccessEnvelope(res);
    }

    @Test
    @DisplayName("GET /user lista paginado; size>50 clampa para 50; sort fora da whitelist e ignorado")
    void getUsersPaginatedAndSanitized() {
        String s = suffix();
        User user = persistedUser("lst" + s, "pw-" + s);
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user?page=0&size=5")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(5))
                .body("data.totalElements", org.hamcrest.Matchers.greaterThanOrEqualTo(1))
                .body("data.totalPages", org.hamcrest.Matchers.greaterThanOrEqualTo(1))
                .body("data.first", equalTo(true))
                .body("data.content", org.hamcrest.Matchers.hasSize(5));

        // size=999 -> clamp 50 no envelope
        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user?size=999")
                .then()
                .statusCode(200)
                .body("data.size", equalTo(50));

        // page negativo -> clamp 0; sort nao-whitelisted nao quebra (descartado)
        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user?page=-3&sort=naoExiste,desc")
                .then()
                .statusCode(200)
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(20));
    }

    @Test
    @DisplayName("GET /user/username/{username} encontra pelo username exato")
    void findByUsername() {
        String s = suffix();
        String username = "usr" + s;
        User user = persistedUser(username, "pw-" + s);
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user/username/" + username)
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.nickname", hasItem(username))
                .body("data.content.userId", hasItem(user.getUserId().toString()));

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user/username/ghost" + s)
                .then()
                .statusCode(200)
                .body("data.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("GET /user/transactions retorna extrato vazio/paginado do principal")
    void getMyTransactionsEmpty() {
        String s = suffix();
        User user = persistedUser("trx" + s, "pw-" + s);
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/user/transactions?page=0&size=20")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.page", equalTo(0))
                .body("data.totalElements", equalTo(0));
    }

    // ------------------------------------------------------------------
    // Admin: ban/unban, grant-reward, revoke wallet
    // ------------------------------------------------------------------

    @Test
    @DisplayName("admin concede COIN, extrato mostra ADMIN_GIVE/CREDIT e revoke debita")
    void grantAndRevokeWallet() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String adminTok = adminToken(admin);
        User user = persistedUser("grt" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .body(Map.of("rewardType", "COIN", "quantity", 1000))
                .when().patch("/user/" + user.getUserId() + "/grant-reward")
                .then()
                .statusCode(204);

        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/transactions")
                .then()
                .statusCode(200)
                .body("data.content.reason", hasItem("ADMIN_GIVE"))
                .body("data.content.operation", hasItem("CREDIT"));

        given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .body(Map.of("type", "SOFT", "amount", 300))
                .when().patch("/user/" + user.getUserId() + "/wallet/revoke")
                .then()
                .statusCode(204);

        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/transactions")
                .then()
                .statusCode(200)
                .body("data.content.reason", hasItems("ADMIN_GIVE", "ADMIN_REVOKE"));
    }

    @Test
    @DisplayName("admin bane (204) e desbane (204); banido perde acesso")
    void banAndUnban() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String adminTok = adminToken(admin);
        User user = persistedUser("ban" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .body(Map.of("type", "TEMPORARY", "expiresIn", 60, "reason", "teste contrato"))
                .when().patch("/user/" + user.getUserId() + "/ban")
                .then()
                .statusCode(204);

        // banido: token passa a ser rejeitado como anonimo (401 vazio)
        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/me")
                .then()
                .statusCode(401)
                .body(equalTo(""));

        given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .when().patch("/user/" + user.getUserId() + "/unban")
                .then()
                .statusCode(204);

        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/me")
                .then()
                .statusCode(200);
    }

    @Test
    @DisplayName("ban TEMPORARY com expiresIn invalido -> 400 INVALID_REQUEST")
    void banWithInvalidExpiresInIs400() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        User user = persistedUser("bin" + s, "pw-" + s);

        given()
                .header("Authorization", "Bearer " + adminToken(admin))
                .contentType("application/json")
                .body(Map.of("type", "TEMPORARY", "expiresIn", 0, "reason", "x"))
                .when().patch("/user/" + user.getUserId() + "/ban")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_REQUEST"));
    }

    // ------------------------------------------------------------------
    // 401/403 (paridade Fase 0)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("sem token: GET /user/me -> 401 corpo vazio")
    void noTokenIs401Empty() {
        given()
                .when().get("/user/me")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }

    @Test
    @DisplayName("token de usuario em endpoint admin -> 403")
    void userTokenOnAdminEndpointIs403() {
        String s = suffix();
        User user = persistedUser("fbd" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());
        UUID targetId = UUID.randomUUID();

        given()
                .header("Authorization", "Bearer " + userTok)
                .contentType("application/json")
                .body(Map.of("rewardType", "COIN", "quantity", 1, "rewardReference", targetId.toString()))
                .when().patch("/user/" + targetId + "/grant-reward")
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName("validacao: email invalido / senha curta -> 400 INVALID_REQUEST")
    void validationIs400() {
        given()
                .contentType("application/json")
                .body(Map.of("email", "nao-e-email", "password", "123"))
                .when().post("/user")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_REQUEST"));

        given()
                .contentType("application/json")
                .body(Map.of("email", "v-" + suffix() + "@t.local", "password", "curta"))
                .when().post("/user")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_REQUEST"));
    }
}
