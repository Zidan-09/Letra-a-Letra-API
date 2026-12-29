package com.letraaletra.api.features.inventory;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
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
 * Contrato HTTP da onda 3 da Fase 7 (feature inventory, base /user):
 * listar itens do principal/terceiro, equipar, consumir e revogar (204).
 * O grant de item e feito via {@code PATCH /user/{id}/grant-reward} (onda 1).
 */
@QuarkusTest
@DisplayName("Inventory contract (onda 3, Fase 7)")
class InventoryContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    AdminRepository adminRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    ItemRepository itemRepository;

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

    private Item persistedEquippableItem(String name) {
        Item item = EquippableItem.create(name, EquippableContext.PROFILE, EquippableCategory.AVATAR,
                "AVATAR/" + name.toLowerCase() + ".webp");
        itemRepository.save(item);
        return item;
    }

    private void grantItem(String adminTok, UUID userId, UUID itemId, int quantity) {
        // RewardFactoryService: item nao-consumivel exige quantity == 1.
        given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .body(Map.of("rewardType", "ITEM", "quantity", quantity, "rewardReference", itemId.toString()))
                .when().patch("/user/" + userId + "/grant-reward")
                .then()
                .statusCode(204)
                .body(equalTo(""));
    }

    @Test
    @DisplayName("grant ITEM -> GET /user/items e /user/{id}/items listam; equip funciona")
    void listAndEquip() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String adminTok = adminToken(admin);
        User user = persistedUser("inv" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        Item item = persistedEquippableItem("Avatar " + s);
        grantItem(adminTok, user.getUserId(), item.getId(), 1);

        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/items")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.items.itemId", hasItem(item.getId().toString()))
                .body("data.items.quantity", hasItem(1));

        // dono via path (sem principal proprio no mapper: usa o path userId)
        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/" + user.getUserId() + "/items")
                .then()
                .statusCode(200)
                .body("data.items.itemId", hasItem(item.getId().toString()));

        given()
                .header("Authorization", "Bearer " + userTok)
                .contentType("application/json")
                .body(Map.of("context", "PROFILE"))
                .when().post("/user/items/" + item.getId() + "/equip")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.movements.itemId", hasItem(item.getId().toString()));
    }

    @Test
    @DisplayName("equip sem possuir -> 404 ITEM_NOT_OWNED; revoke: usuario->403, admin sem posse->404 (paridade E2E fluxo 17)")
    void equipWithoutOwningAndRevoke() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String adminTok = adminToken(admin);
        User user = persistedUser("inv" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        Item item = persistedEquippableItem("Relic " + s);

        // sem grant: equip deve falhar com 404 ITEM_NOT_OWNED (E2E fluxo 13)
        given()
                .header("Authorization", "Bearer " + userTok)
                .contentType("application/json")
                .body(Map.of("context", "PROFILE"))
                .when().post("/user/items/" + item.getId() + "/equip")
                .then()
                .statusCode(404)
                .body("code", equalTo("ITEM_NOT_OWNED"));

        grantItem(adminTok, user.getUserId(), item.getId(), 1);

        // RevokeItemMapper usa principal.auth() como dono: opera sobre o
        // inventario do chamador. Usuario comum -> 403 (USER:EDIT no checker);
        // admin sem o item -> 404 ITEM_NOT_OWNED. Caminho feliz via HTTP e
        // inalcancavel por design (paridade E2E user.flow fluxo 17).
        given()
                .header("Authorization", "Bearer " + userTok)
                .when().delete("/user/items/" + item.getId())
                .then()
                .statusCode(403);

        given()
                .header("Authorization", "Bearer " + adminTok)
                .when().delete("/user/items/" + item.getId())
                .then()
                .statusCode(404)
                .body("code", equalTo("ITEM_NOT_OWNED"));

        // item concedido permanece no inventario do usuario
        given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/user/items")
                .then()
                .statusCode(200)
                .body("data.items.itemId", hasItem(item.getId().toString()));
    }

    @Test
    @DisplayName("sem token: GET /user/items -> 401 corpo vazio")
    void noTokenIs401Empty() {
        given()
                .when().get("/user/items")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }
}
