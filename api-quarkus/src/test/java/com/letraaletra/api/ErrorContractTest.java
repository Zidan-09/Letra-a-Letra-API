package com.letraaletra.api;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.security.PasswordService;
import com.letraaletra.api.shared.domain.security.TokenService;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Contrato de erro da Fase 3 contra os cenarios capturados na Fase 0
 * (`docs/baseline/http-errors/`). Comparacao semantica do corpo
 * (status + codigo + mensagem), headers a parte.
 * Fase 5: rota inexistente sem token passa a ser 401 (paridade Spring,
 * `anyRequest().authenticated()` — ver Fase 0 `404-rota-inexistente.md`,
 * capturado sem token com status 401); o codigo de 404 e exercitado com
 * token valido.
 */
@QuarkusTest
class ErrorContractTest {

    @Inject
    TokenService tokenService;

    @Inject
    UserRepository userRepository;

    @Inject
    PasswordService passwordService;

    @Test
    void healthByteIdentical() {
        given()
                .when().get("/actuator/health")
                .then()
                .statusCode(200)
                .body(equalTo("{\"groups\":[\"liveness\",\"readiness\"],\"status\":\"UP\"}"));
    }

    @Test
    void domainNotFound() {
        given()
                .when().get("/__error-probe/domain-not-found")
                .then()
                .statusCode(404)
                .body("success", equalTo(false))
                .body("code", equalTo("GAME_NOT_FOUND"))
                .body("message", equalTo("game not found"));
    }

    @Test
    void invalidBodyIs400InvalidRequest() {
        given()
                .contentType("application/json")
                .body("{}")
                .when().post("/__error-probe/validate")
                .then()
                .statusCode(400)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_REQUEST"))
                .body("message", equalTo("Requisi\u00e7\u00e3o inv\u00e1lida."));
    }

    @Test
    void malformedJsonIs400InvalidInput() {
        given()
                .contentType("application/json")
                .body("{nao-e-json")
                .when().post("/__error-probe/validate")
                .then()
                .statusCode(400)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_INPUT"))
                .body("message", equalTo("O corpo da requisi\u00e7\u00e3o \u00e9 inv\u00e1lido."));
    }

    @Test
    void unknownRouteIs404ResourceNotFound() {
        // com token valido: a autorizacao passa e o roteamento devolve 404
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = User.create("sx" + suffix, "sx" + suffix + "@test.local",
                passwordService.hash("pw-" + suffix), null);
        userRepository.save(user);
        String token = tokenService.generateUserToken(user.getUserId(), user.getTokenVersion());

        given()
                .header("Authorization", "Bearer " + token)
                .when().get("/rota-que-nao-existe")
                .then()
                .statusCode(404)
                .body("success", equalTo(false))
                .body("code", equalTo("RESOURCE_NOT_FOUND"))
                .body("message", equalTo("Recurso n\u00e3o encontrado."));
    }

    @Test
    void unknownRouteWithoutTokenIs401EmptyBody() {
        // paridade Spring (Fase 5): anyRequest().authenticated() barra antes
        // do roteamento — corpo vazio (sendError 401).
        given()
                .when().get("/rota-que-nao-existe")
                .then()
                .statusCode(401)
                .body(equalTo(""));
    }

    @Test
    void wrongMethodIs405MethodNotAllowed() {
        given()
                .when().delete("/__error-probe/validate")
                .then()
                .statusCode(405)
                .body("success", equalTo(false))
                .body("code", equalTo("METHOD_NOT_ALLOWED"))
                .body("message", equalTo("O m\u00e9todo HTTP n\u00e3o \u00e9 suportado para esta rota."));
    }

    @Test
    void wrongMediaTypeIs415InvalidRequest() {
        given()
                .contentType("text/plain")
                .body("name=x")
                .when().post("/__error-probe/validate")
                .then()
                .statusCode(415)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_REQUEST"))
                .body("message", equalTo("Requisi\u00e7\u00e3o inv\u00e1lida."));
    }

    @Test
    void illegalArgumentFromOwnCodeKeepsMessage() {
        given()
                .when().get("/__error-probe/illegal-own")
                .then()
                .statusCode(400)
                .body("success", equalTo(false))
                .body("code", equalTo("INVALID_REQUEST"))
                .body("message", equalTo("probe illegal argument"));
    }
}
