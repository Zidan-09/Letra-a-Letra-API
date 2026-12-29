package com.letraaletra.api.features.game;

import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.features.game.application.input.CreateGameInput;
import com.letraaletra.api.features.game.application.output.CreateGameOutput;
import com.letraaletra.api.features.game.domain.room.RoomSettings;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contrato HTTP da onda 5 da Fase 7 (feature game): /game/public (sem
 * principal), /game e /game/active (admin), /game/code/{code},
 * /game/active/room-name/{roomName}. Salas criadas via use case real.
 */
@QuarkusTest
@DisplayName("Game contract (onda 5, Fase 7)")
class GameContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    @Inject
    @jakarta.enterprise.inject.Any
    UseCase<CreateGameInput, CreateGameOutput> createGameUseCase;

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private User persistedUser(String username) {
        User user = User.create(username, username + "@t.local", passwordService.hash("pw-" + suffix()), null);
        userRepository.save(user);
        return user;
    }

    private String token(User user) {
        return tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());
    }

    private String createPublicGame(User owner, String roomName) {
        CreateGameOutput output = createGameUseCase.execute(new CreateGameInput(
                roomName,
                new RoomSettings(true, false),
                "sess-" + suffix(),
                owner.getUserId()
        ));
        return output.game().getCode();
    }

    @Test
    @DisplayName("GET /game/public com token lista sala publica; /game/code/{code} resolve")
    void publicGamesAndFindByCode() {
        String s = suffix();
        User owner = persistedUser("go" + s);
        String roomName = "PubRoom" + s;
        String code = createPublicGame(owner, roomName);
        String tok = token(owner);

        given()
                .header("Authorization", "Bearer " + tok)
                .queryParam("page", 0)
                .queryParam("size", 50)
                .when().get("/game/public")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.gameName", hasItem(roomName));

        Response byCode = given()
                .header("Authorization", "Bearer " + tok)
                .when().get("/game/code/" + code)
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.gameId", notNullValue())
                .extract().response();
        assertTrue(byCode.jsonPath().getString("data.gameId").length() >= 8);

        // usuario comum nao e admin: /game e /game/active exigem permissao GAME VIEW
        given()
                .header("Authorization", "Bearer " + token(owner))
                .when().get("/game/active/room-name/" + roomName)
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.content.gameName", hasItem(roomName));

        // codigo inexistente -> 404 do dominio
        given()
                .header("Authorization", "Bearer " + tok)
                .when().get("/game/code/ZZZZZZ")
                .then()
                .statusCode(404);
    }

    @Test
    @DisplayName("GET /game e /game/active sem token -> 401 vazio")
    void protectedGameEndpointsRequireAuth() {
        given().when().get("/game").then().statusCode(401);
        given().when().get("/game/active").then().statusCode(401);
    }

    @Test
    @DisplayName("GET /game/public pagina vazia mantem envelope")
    void publicGamesEnvelope() {
        String tok = token(persistedUser("ge" + suffix()));
        given()
                .header("Authorization", "Bearer " + tok)
                .queryParam("page", 0)
                .queryParam("size", 1)
                .when().get("/game/public")
                .then()
                .statusCode(200)
                .body("success", equalTo(true))
                .body("data.size", equalTo(1))
                .body("data.first", equalTo(true));
    }
}
