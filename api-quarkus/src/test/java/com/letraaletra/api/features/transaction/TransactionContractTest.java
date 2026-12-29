package com.letraaletra.api.features.transaction;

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
import static org.hamcrest.Matchers.notNullValue;

/**
 * Contrato HTTP da onda 2 da Fase 7 (feature transaction) contra o Postgres
 * real: semear via {@code PATCH /user/{id}/grant-reward} (ADMIN_GIVE/CREDIT)
 * e exercitar {@code GET /transaction}, {@code /transaction/{id}},
 * {@code /transaction/user/{userId}} e {@code /transaction/user/username/{name}}.
 */
@QuarkusTest
@DisplayName("Transaction contract (onda 2, Fase 7)")
class TransactionContractTest {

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

    /** Concede COIN via endpoint admin da onda 1 e devolve o token do admin. */
    private String grantCoins(Admin admin, User user, int quantity) {
        given()
                .header("Authorization", "Bearer " + adminToken(admin))
                .contentType("application/json")
                .body(Map.of("rewardType", "COIN", "quantity", quantity))
                .when().patch("/user/" + user.getUserId() + "/grant-reward")
                .then()
                .statusCode(204);
        return adminToken(admin);
    }

    @Test
    @DisplayName("GET /transaction lista paginado (size clamp 50) e contem a transacao semeada")
    void listTransactions() {
        String s = suffix();
        Admin admin = persistedSuperAdmin();
        User user = persistedUser("txl" + s, "pw-" + s);
        String adm = grantCoins(admin, user, 500);

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/transaction?page=0&size=5")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(5))
                .body("data.totalElements", org.hamcrest.Matchers.greaterThanOrEqualTo(1));

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/transaction?size=999")
                .then()
                .statusCode(200)
                .body("data.size", equalTo(50));

        // busca por usuario (page 0 do usuario semeado — deterministico)
        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/transaction/user/" + user.getUserId() + "?page=0&size=20&sort=createdAt,desc")
                .then()
                .statusCode(200)
                .body("data.content.reason", hasItem("ADMIN_GIVE"))
                .body("data.content.operation", hasItem("CREDIT"))
                .body("data.content.userId", hasItem(user.getUserId().toString()));
    }

    @Test
    @DisplayName("GET /transaction/{id} retorna a transacao semeada; username resolve o dono")
    void findByIdAndUsername() {
        String s = suffix();
        Admin admin = persistedSuperAdmin();
        User user = persistedUser("txu" + s, "pw-" + s);
        String adm = grantCoins(admin, user, 700);

        Response byUser = given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/transaction/user/" + user.getUserId() + "?page=0&size=20&sort=createdAt,desc")
                .then()
                .statusCode(200)
                .extract().response();
        String txId = byUser.jsonPath().getString("data.content[0].transactionId");

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/transaction/" + txId)
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.transaction.transactionId", equalTo(txId))
                .body("data.transaction.userId", equalTo(user.getUserId().toString()))
                .body("data.transaction.reason", equalTo("ADMIN_GIVE"))
                .body("data.transaction.operation", equalTo("CREDIT"))
                .body("data.transaction.amount", equalTo(700));

        given()
                .header("Authorization", "Bearer " + adm)
                .when().get("/transaction/user/username/" + user.getUsername() + "?page=0&size=20")
                .then()
                .statusCode(200)
                .body("data.content.transactionId", hasItem(txId))
                .body("data.content.username", hasItem(user.getUsername()));
    }

    @Test
    @DisplayName("sem token: GET /transaction -> 401 vazio; token de usuario -> 403")
    void authParity() {
        given()
                .when().get("/transaction")
                .then()
                .statusCode(401)
                .body(equalTo(""));

        String s = suffix();
        User user = persistedUser("tfa" + s, "pw-" + s);
        given()
                .header("Authorization", "Bearer " + userToken(user))
                .when().get("/transaction")
                .then()
                .statusCode(403);

        // id inexistente com admin valido -> nao-200 (404 de dominio ou quoted)
        Admin admin = persistedSuperAdmin();
        given()
                .header("Authorization", "Bearer " + adminToken(admin))
                .when().get("/transaction/" + UUID.randomUUID())
                .then()
                .statusCode(org.hamcrest.Matchers.anyOf(equalTo(404), equalTo(400)));
    }
}
