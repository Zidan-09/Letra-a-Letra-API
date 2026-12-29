package com.letraaletra.api.features.offers;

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
import static org.hamcrest.Matchers.notNullValue;

/**
 * Contrato HTTP da onda 3 da Fase 7 (feature offers, base /offer): registro
 * (recompensa COIN), find, listagem, enable/disable (id apos o verbo) e delete.
 */
@QuarkusTest
@DisplayName("Offer contract (onda 3, Fase 7)")
class OfferContractTest {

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

    private Map<String, Object> offerBody(String title) {
        return Map.of(
                "title", title,
                "coinType", "SOFT",
                "price", 100,
                "rewards", List.of(Map.of("rewardType", "COIN", "quantity", 50)),
                "repeatable", true,
                "hasExpiration", false,
                "expiresIn", 0);
    }

    @Test
    @DisplayName("POST/GET/PATCH enable|disable/DELETE /offer funcionam (paths com id apos o verbo)")
    void offerLifecycle() {
        String s = suffix();
        Admin admin = persistedAdminWithAllPermissions();
        String token = adminToken(admin);

        Response created = given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(offerBody("Oferta " + s))
                .when().post("/offer")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.offer.offerId", notNullValue())
                .body("data.offer.title", equalTo("Oferta " + s))
                .body("data.offer.coinType", equalTo("SOFT"))
                .extract().response();
        String offerId = created.jsonPath().getString("data.offer.offerId");

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/offer/" + offerId)
                .then()
                .statusCode(200)
                .body("data.offer.offerId", equalTo(offerId));

        given()
                .header("Authorization", "Bearer " + token)
                .queryParam("page", 0)
                .queryParam("size", 5)
                .when().get("/offer")
                .then()
                .statusCode(200)
                .body("data.page", equalTo(0))
                .body("data.size", equalTo(5));

        // Offer.create nasce inativa; disable() em oferta inativa lanca
        // InvalidOfferStatusException (400). Sequencia: enable -> disable -> enable.
        given()
                .header("Authorization", "Bearer " + token)
                .when().patch("/offer/enable/" + offerId)
                .then()
                .statusCode(200)
                .body("data.offer.active", equalTo(true));

        given()
                .header("Authorization", "Bearer " + token)
                .when().patch("/offer/disable/" + offerId)
                .then()
                .statusCode(200)
                .body("data.offer.active", equalTo(false));

        given()
                .header("Authorization", "Bearer " + token)
                .when().patch("/offer/enable/" + offerId)
                .then()
                .statusCode(200)
                .body("data.offer.active", equalTo(true));

        given()
                .header("Authorization", "Bearer " + token)
                .when().delete("/offer/" + offerId)
                .then()
                .statusCode(200)
                .body("data.offer.offerId", equalTo(offerId));
    }

    @Test
    @DisplayName("sem token -> 401 vazio; token de usuario em POST /offer -> 403")
    void authParity() {
        String s = suffix();

        given()
                .when().get("/offer")
                .then()
                .statusCode(401)
                .body(equalTo(""));

        User user = persistedUser("off" + s, "pw-" + s);
        String userTok = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + userTok)
                .contentType("application/json")
                .body(offerBody("X " + s))
                .when().post("/offer")
                .then()
                .statusCode(403);
    }
}
