package com.letraaletra.api;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
@TestProfile(RateLimitContractTest.RateLimitProfile.class)
class RateLimitContractTest {

    public static class RateLimitProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("app.rate-limit.enabled", "true");
        }
    }

    @Test
    @DisplayName("31a requisicao protegida em 60s retorna 429 com Retry-After")
    void rateLimitReturns429() {
        for (int i = 0; i < 30; i++) {
            given()
                    .contentType("application/json")
                    .body("{}")
                    .when().post("/user");
        }

        given()
                .contentType("application/json")
                .body("{}")
                .when().post("/user")
                .then()
                .statusCode(429)
                .header("Retry-After", equalTo("60"))
                .body("success", equalTo(false))
                .body("code", equalTo("RATE_LIMIT_EXCEEDED"))
                .body("message", equalTo("Muitas requisições. Tente novamente em instantes."));
    }
}
