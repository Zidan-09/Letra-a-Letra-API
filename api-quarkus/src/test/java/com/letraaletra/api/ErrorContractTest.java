package com.letraaletra.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Contrato de erro da Fase 3 contra os cenarios capturados na Fase 0
 * (`docs/baseline/http-errors/`). Comparacao semantica do corpo
 * (status + codigo + mensagem), headers a parte.
 */
@QuarkusTest
class ErrorContractTest {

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
        given()
                .when().get("/rota-que-nao-existe")
                .then()
                .statusCode(404)
                .body("success", equalTo(false))
                .body("code", equalTo("RESOURCE_NOT_FOUND"))
                .body("message", equalTo("Recurso n\u00e3o encontrado."));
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
