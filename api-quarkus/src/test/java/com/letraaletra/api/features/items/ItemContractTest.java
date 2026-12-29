package com.letraaletra.api.features.items;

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

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contrato HTTP da onda 3 da Fase 7 (feature items, base /admin/items):
 * CRUD multipart (1x1 PNG), listagem paginada/filtrada, enable/disable/delete
 * e paridade 401/403.
 */
@QuarkusTest
@DisplayName("Item contract (onda 3, Fase 7)")
class ItemContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    AdminRepository adminRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    private static final byte[] PNG_1X1 = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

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

    private File pngFile() throws Exception {
        Path tmp = Files.createTempFile("asset-" + suffix(), ".png");
        Files.write(tmp, PNG_1X1);
        return tmp.toFile();
    }

    private Response createEquippableItem(String token, String name) throws Exception {
        return given()
                .header("Authorization", "Bearer " + token)
                .contentType("multipart/form-data")
                .multiPart("name", name)
                .multiPart("kind", "EQUIPPABLE")
                .multiPart("category", "AVATAR")
                .multiPart("context", "PROFILE")
                .multiPart("asset", pngFile(), "image/png")
                .when().post("/admin/items")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.itemId", notNullValue())
                .body("data.name", equalTo(name))
                .body("data.kind", equalTo("EQUIPPABLE"))
                .body("data.category", equalTo("AVATAR"))
                .body("data.context", equalTo("PROFILE"))
                .extract().response();
    }

    @Test
    @DisplayName("POST /admin/items multipart cria equipavel com assetPath AVATAR/{slug}.webp")
    void createItemMultipart() throws Exception {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        // nome ASCII: o encoding do multipart pode variar entre stacks; o
        // slug derivado (sem acento/espacos) e o que a E2E usa (LIKE).
        String name = "Chapeu " + s;

        Response created = createEquippableItem(adminToken(admin), name);

        // LocalItemAssetStorage (!prod): chave = CATEGORIA/Slug.webp
        String assetPath = created.jsonPath().getString("data.assetPath");
        assertTrue(assetPath != null && assetPath.startsWith("AVATAR/") && assetPath.endsWith(".webp"),
                "assetPath inesperado: " + assetPath);
        assertTrue(assetPath.contains("chapeu"), "slug esperado: " + assetPath);
    }

    @Test
    @DisplayName("GET /admin/items/{id}, listagem filtrada, PATCH disable/enable e DELETE")
    void itemLifecycle() throws Exception {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String token = adminToken(admin);

        Response created = createEquippableItem(token, "Item " + s);
        String itemId = created.jsonPath().getString("data.itemId");

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/admin/items/" + itemId)
                .then()
                .statusCode(200)
                .body("data.itemId", equalTo(itemId))
                .body("data.available", equalTo(true));

        given()
                .header("Authorization", "Bearer " + token)
                .queryParam("kind", "EQUIPPABLE")
                .queryParam("available", true)
                .queryParam("size", 5)
                .when().get("/admin/items")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(5));

        given()
                .header("Authorization", "Bearer " + token)
                .when().patch("/admin/items/" + itemId + "/disable")
                .then()
                .statusCode(200)
                .body("data.available", equalTo(false));

        given()
                .header("Authorization", "Bearer " + token)
                .when().patch("/admin/items/" + itemId + "/enable")
                .then()
                .statusCode(200)
                .body("data.available", equalTo(true));

        given()
                .header("Authorization", "Bearer " + token)
                .when().delete("/admin/items/" + itemId)
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.itemId", equalTo(itemId));
    }

    @Test
    @DisplayName("PUT /admin/items/{id} multipart atualiza nome")
    void updateItemMultipart() throws Exception {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String token = adminToken(admin);

        Response created = createEquippableItem(token, "Antigo " + s);
        String itemId = created.jsonPath().getString("data.itemId");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("multipart/form-data")
                .multiPart("name", "Novo " + s)
                .multiPart("isNewAsset", "false")
                .when().put("/admin/items/" + itemId)
                .then()
                .statusCode(200)
                .body("data.itemId", equalTo(itemId))
                .body("data.name", equalTo("Novo " + s));
    }

    @Test
    @DisplayName("sem token -> 401 vazio; token de usuario -> 403")
    void authParity() {
        String s = suffix();

        given()
                .when().get("/admin/items")
                .then()
                .statusCode(401)
                .body(equalTo(""));

        User user = persistedUser("itm" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/admin/items")
                .then()
                .statusCode(403);
    }
}
