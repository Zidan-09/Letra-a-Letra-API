package com.letraaletra.api.features.levels;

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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Contrato HTTP da onda 3 da Fase 7 (feature levels, base /level): CRUD,
 * find por id/valor e listagem paginada; recompensas COIN (sem referencia).
 */
@QuarkusTest
@DisplayName("Level contract (onda 3, Fase 7)")
class LevelContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    AdminRepository adminRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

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

    private Map<String, Object> levelBody(int level, int coins) {
        return Map.of(
                "level", level,
                "rewards", List.of(Map.of(
                        "rewardType", "COIN",
                        "rewardReference", UUID.randomUUID().toString(),
                        "quantity", coins)));
    }

    @Test
    @DisplayName("POST/GET/PUT /level e GET /level/value/{value} funcionam")
    void levelLifecycle() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String token = adminToken(admin);
        int value = 900_000 + ThreadLocalRandom.current().nextInt(90_000);

        Response created = given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(levelBody(value, 150))
                .when().post("/level")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.level.levelId", notNullValue())
                .body("data.level.value", equalTo(value))
                .extract().response();
        String levelId = created.jsonPath().getString("data.level.levelId");

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/level/" + levelId)
                .then()
                .statusCode(200)
                .body("data.level.value", equalTo(value));

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/level/value/" + value)
                .then()
                .statusCode(200)
                .body("data.level.levelId", equalTo(levelId));

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(levelBody(value, 300))
                .when().put("/level/" + levelId)
                .then()
                .statusCode(200)
                .body("data.level.levelId", equalTo(levelId));

        given()
                .header("Authorization", "Bearer " + token)
                .queryParam("page", 0)
                .queryParam("size", 5)
                .when().get("/level")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(5));
    }

    @Test
    @DisplayName("sem token -> 401 vazio")
    void noTokenIs401Empty() {
        given()
                .when().get("/level")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }
}
