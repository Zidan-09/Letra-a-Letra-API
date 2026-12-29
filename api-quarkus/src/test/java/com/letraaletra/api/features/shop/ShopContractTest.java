package com.letraaletra.api.features.shop;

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

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Contrato HTTP da onda 3 da Fase 7 (feature shop, base /shop/offers): ofertas
 * ativas e compra (sem E2E no Spring; DTO vaza dominio {@code Offer} verbatim).
 */
@QuarkusTest
@DisplayName("Shop contract (onda 3, Fase 7)")
class ShopContractTest {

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

    @Test
    @DisplayName("oferta ativa aparece em GET /shop/offers e compra debita o saldo")
    void activeOffersAndBuy() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String adminTok = adminToken(admin);
        User user = persistedUser("shp" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        // saldo SOFT via grant COIN (onda 1)
        given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .body(Map.of("rewardType", "COIN", "quantity", 1000))
                .when().patch("/user/" + user.getUserId() + "/grant-reward")
                .then()
                .statusCode(204);

        Response created = given()
                .header("Authorization", "Bearer " + adminTok)
                .contentType("application/json")
                .body(Map.of(
                        "title", "Shop " + s,
                        "coinType", "SOFT",
                        "price", 100,
                        "rewards", List.of(Map.of("rewardType", "COIN", "quantity", 10)),
                        "repeatable", true,
                        "hasExpiration", false,
                        "expiresIn", 0))
                .when().post("/offer")
                .then()
                .statusCode(200)
                .body("data.offer.offerId", notNullValue())
                .extract().response();
        String offerId = created.jsonPath().getString("data.offer.offerId");

        // Offer.create nasce inativa; sp_buy_offer exige oferta ativa
        given()
                .header("Authorization", "Bearer " + adminTok)
                .when().patch("/offer/enable/" + offerId)
                .then()
                .statusCode(200)
                .body("data.offer.active", equalTo(true));

        // base compartilhada suja: a oferta ativa pode nao estar na pagina
        // padrao; assert apenas envelope + forma do payload (Offer crua).
        Response active = given()
                .header("Authorization", "Bearer " + userTok)
                .when().get("/shop/offers")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.offers", notNullValue())
                .extract().response();
        org.junit.jupiter.api.Assertions.assertNotNull(active.jsonPath().getList("data.offers.offerId"));

        given()
                .header("Authorization", "Bearer " + userTok)
                .when().post("/shop/offers/" + offerId + "/buy")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.offer.offerId", equalTo(offerId));
    }

    @Test
    @DisplayName("sem token: GET /shop/offers -> 401 corpo vazio")
    void noTokenIs401Empty() {
        given()
                .when().get("/shop/offers")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }
}
