package com.letraaletra.api.features.friend;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Contrato HTTP da onda 3 da Fase 7 (feature friend, base /friend): ciclo de
 * vida completo — request, pending (ambos os lados), reject, novo request,
 * cancel, novo request, accept, lista, remove.
 */
@QuarkusTest
@DisplayName("Friend contract (onda 3, Fase 7)")
class FriendContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private User persistedUser(String username, String password) {
        User user = User.create(username, username + "@t.local", passwordService.hash(password), null);
        userRepository.save(user);
        return user;
    }

    private String token(User user) {
        return tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());
    }

    private void patch(String token, String path, UUID friendId) {
        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(Map.of("friendId", friendId.toString()))
                .when().patch(path)
                .then()
                .statusCode(200)
                .body("success", equalTo(true));
    }

    @Test
    @DisplayName("ciclo completo: request -> pending -> reject/cancel -> accept -> lista -> remove")
    void friendLifecycle() {
        String s = suffix();
        User a = persistedUser("fa" + s, "pw-" + s);
        User b = persistedUser("fb" + s, "pw-" + s);
        String tokA = token(a);
        String tokB = token(b);

        // A envia pedido para B
        Response sent = given()
                .header("Authorization", "Bearer " + tokA)
                .contentType("application/json")
                .body(Map.of("friendId", b.getUserId().toString()))
                .when().post("/friend/request")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.request.friendId", notNullValue())
                .body("data.request.status", equalTo("PENDING"))
                .body("data.request.direction", equalTo("SENT"))
                .extract().response();
        String friendId = sent.jsonPath().getString("data.request.friendId");
        // FriendResponse.friendId = outra parte (otherParty do viewer), nao o id da amizade
        org.junit.jupiter.api.Assertions.assertEquals(b.getUserId().toString(), friendId);

        // B ve o pedido recebido; A ve o enviado
        given()
                .header("Authorization", "Bearer " + tokB)
                .when().get("/friend/pending")
                .then()
                .statusCode(200)
                .body("data.requests.friendId", hasItem(a.getUserId().toString()))
                .body("data.requests.direction", hasItem("RECEIVED"));

        given()
                .header("Authorization", "Bearer " + tokA)
                .when().get("/friend/pending/sent")
                .then()
                .statusCode(200)
                .body("data.requests.friendId", hasItem(friendId))
                .body("data.requests.direction", hasItem("SENT"));

        // B rejeita; A envia de novo; A cancela; A envia de novo; B aceita
        patch(tokB, "/friend/reject", a.getUserId());

        given()
                .header("Authorization", "Bearer " + tokA)
                .contentType("application/json")
                .body(Map.of("friendId", b.getUserId().toString()))
                .when().post("/friend/request")
                .then()
                .statusCode(200);

        patch(tokA, "/friend/cancel", b.getUserId());

        given()
                .header("Authorization", "Bearer " + tokA)
                .contentType("application/json")
                .body(Map.of("friendId", b.getUserId().toString()))
                .when().post("/friend/request")
                .then()
                .statusCode(200);

        patch(tokB, "/friend/accept", a.getUserId());

        // lista de amigos dos dois lados (default sort DESC requestDate)
        given()
                .header("Authorization", "Bearer " + tokA)
                .queryParam("page", 0)
                .queryParam("size", 5)
                .when().get("/friend")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.page", equalTo(0))
                .body("data.content.friendId", hasItem(friendId))
                .body("data.content.status", hasItems("ACCEPT"));

        // remove a amizade
        patch(tokA, "/friend/remove", b.getUserId());

        given()
                .header("Authorization", "Bearer " + tokA)
                .queryParam("size", 50)
                .when().get("/friend")
                .then()
                .statusCode(200)
                .body("data.content.friendId", org.hamcrest.Matchers.not(hasItem(friendId)));
    }

    @Test
    @DisplayName("sem token: GET /friend -> 401 corpo vazio")
    void noTokenIs401Empty() {
        given()
                .when().get("/friend")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }
}
